package tn.esprit.unilearn.reclamation.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.unilearn.reclamation.client.QuizClient;
import tn.esprit.unilearn.reclamation.dto.QuizContestRequest;
import tn.esprit.unilearn.reclamation.dto.remote.AttemptDto;
import tn.esprit.unilearn.reclamation.dto.remote.QuizDto;
import tn.esprit.unilearn.reclamation.entity.Claim;
import tn.esprit.unilearn.reclamation.entity.ClaimPriority;
import tn.esprit.unilearn.reclamation.entity.ClaimType;
import tn.esprit.unilearn.reclamation.exception.ApiException;
import tn.esprit.unilearn.reclamation.repository.ClaimRepository;

import java.time.LocalDateTime;
import java.util.Comparator;

/**
 * FONCTIONNALITE SYNCHRONE n.1 (1 microservice : MS2 Quiz)
 * Contester sa note a un quiz : MS3 verifie dans MS2 que l'etudiant a REELLEMENT passe ce quiz
 * et copie sa note officielle. L'etudiant ne peut donc pas inventer une note ni contester un quiz
 * qu'il n'a pas passe.
 */
@Service
@Transactional
public class QuizContestService {

    private static final Logger log = LoggerFactory.getLogger(QuizContestService.class);

    private final QuizClient quizClient;
    private final ClaimRepository repo;

    /** Delai de contestation apres la tentative (7 jours par defaut). */
    @Value("${unilearn.quiz-contest.max-days:7}")
    private int maxDays;

    public QuizContestService(QuizClient quizClient, ClaimRepository repo) {
        this.quizClient = quizClient;
        this.repo = repo;
    }

    public Claim contest(QuizContestRequest req) {
        // Regle 1 : le quiz doit exister dans MS2, sinon 404
        QuizDto quiz;
        try {
            quiz = quizClient.findById(req.quizId());
        } catch (FeignException.NotFound e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Quiz " + req.quizId() + " introuvable dans MS2");
        }

        // Regle 2 : l'etudiant doit avoir passe ce quiz (resultats de MS2), sinon 404
        //   (resultats de l'etudiant lui-meme : MS2 reserve /api/quizzes/{id}/results aux enseignants)
        AttemptDto attempt = quizClient.resultsOfStudent(req.studentId()).stream()
                .filter(r -> req.quizId().equals(r.quizId()))
                .map(r -> r.toAttempt(req.studentId()))
                .max(Comparator.comparing(AttemptDto::date))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "L'etudiant " + req.studentId() + " n'a aucune tentative au quiz " + quiz.id()));

        // Regle 3 : delai de contestation depasse, sinon 409
        if (attempt.date().isBefore(LocalDateTime.now().minusDays(maxDays))) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Delai de contestation depasse : tentative du " + attempt.date().toLocalDate()
                            + " (maximum " + maxDays + " jours)");
        }

        // Regle 4 : rien a contester si l'etudiant a deja la note maximale, sinon 409
        int max = quiz.maxScore();
        if (max > 0 && attempt.score() >= max) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Note maximale deja obtenue (" + attempt.score() + "/" + max + ") : rien a contester");
        }

        // Regle 5 : une seule contestation par tentative, sinon 409
        String reference = "QUIZ-" + quiz.id() + "-ATTEMPT-" + attempt.id();
        if (repo.existsByStudentIdAndTypeAndReferenceId(req.studentId(), ClaimType.QUIZ_GRADE, reference)) {
            throw new ApiException(HttpStatus.CONFLICT, "Cette tentative est deja contestee");
        }

        Claim claim = new Claim();
        claim.setType(ClaimType.QUIZ_GRADE);
        claim.setStudentId(req.studentId());
        claim.setCourseId(quiz.courseId());
        claim.setReferenceId(reference);
        claim.setSubject("Contestation de la note du quiz \"" + quiz.title() + "\"");
        claim.setDescription(req.reason());
        claim.setContestedScore(attempt.score());
        claim.setMaxScore(max);
        claim.setIncidentDate(attempt.date().toLocalDate());
        claim.setAssignedTo("equipe-pedagogique-cours-" + quiz.courseId());

        // Regle 6 : priorite HAUTE si la note est sous la moyenne (l'enjeu est plus grand pour l'etudiant)
        claim.setPriority(max > 0 && attempt.score() * 2 < max ? ClaimPriority.HIGH : ClaimPriority.NORMAL);

        Claim saved = repo.save(claim);
        log.info("Contestation {} : {} conteste {}/{} au quiz {} (priorite {})",
                saved.getId(), req.studentId(), attempt.score(), max, quiz.id(), saved.getPriority());
        return saved;
    }
}
