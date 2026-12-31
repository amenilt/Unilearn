package com.unilearn.quiz.service;

import com.unilearn.quiz.dto.DisputeRequest;
import com.unilearn.quiz.dto.DisputeResponse;
import com.unilearn.quiz.entity.Attempt;
import com.unilearn.quiz.entity.DisputeStatus;
import com.unilearn.quiz.entity.Quiz;
import com.unilearn.quiz.entity.ScoreDispute;
import com.unilearn.quiz.exception.ConflictException;
import com.unilearn.quiz.exception.ForbiddenException;
import com.unilearn.quiz.exception.ResourceNotFoundException;
import com.unilearn.quiz.feignClient.ClaimCreateRequest;
import com.unilearn.quiz.feignClient.ClaimDto;
import com.unilearn.quiz.feignClient.CoursClient;
import com.unilearn.quiz.feignClient.CourseDto;
import com.unilearn.quiz.feignClient.ReclamationClient;
import com.unilearn.quiz.messaging.ClaimResolvedEvent;
import com.unilearn.quiz.repository.AttemptRepository;
import com.unilearn.quiz.repository.ScoreDisputeRepository;
import feign.FeignException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Contestation de note.
 * Fonction synchrone vers 2 microservices : MS1 (le cours est-il encore actif ?) puis
 * MS3 (creation de la reclamation qui portera la decision).
 * La decision revient de facon asynchrone par l'evenement claim.resolved.
 */
@Service
@Transactional
public class DisputeService {
    /** Delai pour contester une note apres la tentative. */
    static final Duration DISPUTE_WINDOW = Duration.ofDays(7);

    private final AttemptRepository attemptRepository;
    private final ScoreDisputeRepository disputeRepository;
    private final CoursClient coursClient;
    private final ReclamationClient reclamationClient;
    private final Clock clock;

    public DisputeService(AttemptRepository attemptRepository, ScoreDisputeRepository disputeRepository,
                          CoursClient coursClient, ReclamationClient reclamationClient, Clock clock) {
        this.attemptRepository = attemptRepository;
        this.disputeRepository = disputeRepository;
        this.coursClient = coursClient;
        this.reclamationClient = reclamationClient;
        this.clock = clock;
    }

    // =====================================================================
    // Fonction synchrone n°3 (MS2 -> MS1 + MS3) : contester une note
    // =====================================================================

    public DisputeResponse create(Long attemptId, DisputeRequest request) {
        Attempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Tentative " + attemptId + " introuvable"));

        // Regle 1 : seul l'auteur de la tentative peut la contester
        if (!attempt.getStudentId().equals(request.studentId())) {
            throw new ForbiddenException("Seul l'etudiant qui a passe la tentative peut la contester");
        }
        // Regle 2 : une seule contestation par tentative
        if (disputeRepository.existsByAttemptId(attemptId)) {
            throw new ConflictException("La tentative " + attemptId + " est deja contestee");
        }
        // Regle 3 : delai de 7 jours apres la tentative
        LocalDateTime now = LocalDateTime.now(clock);
        if (attempt.getDate().plus(DISPUTE_WINDOW).isBefore(now)) {
            throw new ConflictException("Delai de contestation depasse (" + DISPUTE_WINDOW.toDays() + " jours)");
        }

        Quiz quiz = attempt.getQuiz();
        int maxScore = QuizService.maxScore(quiz);

        // Regle 4 (appel MS1) : le cours existe et n'est pas archive
        CourseDto course = fetchCourse(quiz.getCourseId());
        if (course.isArchived()) {
            throw new ConflictException("Le cours " + course.id() + " est archive : plus aucune contestation possible");
        }

        // Appel MS3 : la contestation devient une reclamation suivie par l'equipe pedagogique
        ClaimDto claim;
        try {
            claim = reclamationClient.create(new ClaimCreateRequest(
                    attempt.getStudentId(),
                    quiz.getCourseId(),
                    "Contestation de note - quiz \"" + quiz.getTitle() + "\"",
                    "Tentative n°" + attempt.getId() + " du " + attempt.getDate().toLocalDate()
                            + " : score " + attempt.getScore() + "/" + maxScore
                            + " au quiz \"" + quiz.getTitle() + "\" du cours \"" + course.title() + "\". Motif : "
                            + request.reason().trim()));
        } catch (FeignException.Conflict exception) {
            // Regle 4 de MS3 : l'etudiant a deja une reclamation COURSE sur ce cours -> 409 (pas une panne)
            throw new ConflictException("Une reclamation existe deja pour le cours " + quiz.getCourseId()
                    + " dans MS3 : la contestation n'a pas ete creee");
        }

        ScoreDispute dispute = new ScoreDispute();
        dispute.setAttemptId(attempt.getId());
        dispute.setQuizId(quiz.getId());
        dispute.setCourseId(quiz.getCourseId());
        dispute.setStudentId(attempt.getStudentId());
        dispute.setScoreAtDispute(attempt.getScore());
        dispute.setMaxScore(maxScore);
        dispute.setReason(request.reason().trim());
        dispute.setClaimId(claim.id());
        dispute.setStatus(DisputeStatus.OPEN);
        dispute.setCreatedAt(now);
        return toResponse(disputeRepository.save(dispute));
    }

    @Transactional(readOnly = true)
    public List<DisputeResponse> findByStudent(String studentId) {
        return disputeRepository.findByStudentIdOrderByCreatedAtDesc(studentId).stream().map(this::toResponse).toList();
    }

    // =====================================================================
    // Fonction asynchrone n°3 : appliquer la decision de MS3 (claim.resolved)
    // =====================================================================

    /**
     * Idempotent : une reclamation qui n'est pas une contestation, ou une contestation deja traitee,
     * est ignoree. RESOLVED -> la tentative est annulee (l'etudiant peut repasser le quiz) ;
     * REJECTED -> la note est confirmee.
     */
    public String applyClaimDecision(ClaimResolvedEvent event) {
        if (event.claimId() == null || event.status() == null) {
            return "ignore (claimId ou status absent)";
        }
        ScoreDispute dispute = disputeRepository.findByClaimId(event.claimId()).orElse(null);
        if (dispute == null) {
            return "ignore (pas une contestation de note)";
        }
        if (dispute.getStatus() != DisputeStatus.OPEN) {
            return "ignore (contestation " + dispute.getId() + " deja " + dispute.getStatus() + ")";
        }
        switch (event.status().toUpperCase()) {
            case "RESOLVED" -> {
                dispute.setStatus(DisputeStatus.ACCEPTED);
                attemptRepository.findById(dispute.getAttemptId()).ifPresent(attemptRepository::delete);
            }
            case "REJECTED" -> dispute.setStatus(DisputeStatus.REJECTED);
            default -> {
                return "ignore (statut " + event.status() + " non final)";
            }
        }
        dispute.setResolvedAt(LocalDateTime.now(clock));
        disputeRepository.save(dispute);
        return dispute.getStatus() == DisputeStatus.ACCEPTED
                ? "contestation " + dispute.getId() + " acceptee, tentative " + dispute.getAttemptId() + " annulee"
                : "contestation " + dispute.getId() + " refusee, note confirmee";
    }

    private CourseDto fetchCourse(Long courseId) {
        try {
            return coursClient.findById(courseId);
        } catch (FeignException.NotFound exception) {
            throw new ResourceNotFoundException("Cours " + courseId + " introuvable dans MS1");
        }
    }

    private DisputeResponse toResponse(ScoreDispute d) {
        return new DisputeResponse(d.getId(), d.getAttemptId(), d.getQuizId(), d.getCourseId(), d.getStudentId(),
                d.getScoreAtDispute(), d.getMaxScore(), d.getReason(), d.getClaimId(), d.getStatus(),
                d.getCreatedAt(), d.getResolvedAt());
    }
}
