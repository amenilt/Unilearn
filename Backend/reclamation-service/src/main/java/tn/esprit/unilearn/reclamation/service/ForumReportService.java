package tn.esprit.unilearn.reclamation.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.unilearn.reclamation.client.ForumClient;
import tn.esprit.unilearn.reclamation.dto.ForumReportRequest;
import tn.esprit.unilearn.reclamation.dto.remote.ForumQuestionDto;
import tn.esprit.unilearn.reclamation.entity.Claim;
import tn.esprit.unilearn.reclamation.entity.ClaimPriority;
import tn.esprit.unilearn.reclamation.entity.ClaimType;
import tn.esprit.unilearn.reclamation.exception.ApiException;
import tn.esprit.unilearn.reclamation.repository.ClaimRepository;

/**
 * FONCTIONNALITE SYNCHRONE n.2 (1 microservice : MS4 Forum)
 * Signaler une question ou une reponse du forum (moderation).
 * MS3 verifie dans MS4 que le message existe et recupere son auteur ;
 * la priorite monte automatiquement avec le nombre de signalements.
 */
@Service
@Transactional
public class ForumReportService {

    private static final Logger log = LoggerFactory.getLogger(ForumReportService.class);

    private final ForumClient forumClient;
    private final ClaimRepository repo;

    public ForumReportService(ForumClient forumClient, ClaimRepository repo) {
        this.forumClient = forumClient;
        this.repo = repo;
    }

    public Claim report(ForumReportRequest req) {
        // Regle 1 : la question doit exister dans MS4, sinon 404
        ForumQuestionDto question;
        try {
            question = forumClient.findById(req.questionId());
        } catch (FeignException.NotFound e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Question " + req.questionId() + " introuvable dans MS4");
        }

        // Regle 2 : si une reponse est visee, elle doit appartenir a cette question, sinon 404
        String targetAuthor = question.authorId();
        String targetText = question.title();
        String reference = "FORUM-" + question.id();
        if (req.answerId() != null && !req.answerId().isBlank()) {
            ForumQuestionDto.Answer answer = question.answers() == null ? null : question.answers().stream()
                    .filter(a -> a.id().equals(req.answerId())).findFirst().orElse(null);
            if (answer == null) {
                throw new ApiException(HttpStatus.NOT_FOUND,
                        "Reponse " + req.answerId() + " introuvable dans la question " + question.id());
            }
            targetAuthor = answer.authorId();
            targetText = answer.body();
            reference += "-ANSWER-" + answer.id();
        }

        // Regle 3 : on ne peut pas signaler son propre message, sinon 409
        if (req.reporterId().equals(targetAuthor)) {
            throw new ApiException(HttpStatus.CONFLICT, "Impossible de signaler son propre message");
        }

        // Regle 4 : un utilisateur ne signale le meme message qu'une seule fois, sinon 409
        if (repo.existsByStudentIdAndTypeAndReferenceId(req.reporterId(), ClaimType.FORUM_REPORT, reference)) {
            throw new ApiException(HttpStatus.CONFLICT, "Vous avez deja signale ce message");
        }

        // Regle 5 : priorite selon le nombre de signalements deja recus et la gravite du motif
        long previousReports = repo.countByTypeAndReferenceId(ClaimType.FORUM_REPORT, reference);
        ClaimPriority priority = previousReports >= 2 ? ClaimPriority.URGENT
                : previousReports == 1 ? ClaimPriority.HIGH : ClaimPriority.NORMAL;
        if (req.reason() == ForumReportRequest.ReportReason.HARASSMENT) {
            priority = priority.max(ClaimPriority.HIGH); // le harcelement est toujours traite en priorite
        }

        Claim claim = new Claim();
        claim.setType(ClaimType.FORUM_REPORT);
        claim.setStudentId(req.reporterId());
        claim.setTargetUserId(targetAuthor);
        claim.setCourseId(question.courseId());
        claim.setReferenceId(reference);
        claim.setSubject("Signalement forum (" + req.reason() + ") : " + abbreviate(targetText, 80));
        claim.setDescription(req.details() == null || req.details().isBlank() ? "Motif : " + req.reason() : req.details());
        claim.setPriority(priority);
        claim.setAssignedTo("moderation");

        Claim saved = repo.save(claim);
        log.info("Signalement {} : {} signale {} ({} signalement(s) au total, priorite {})",
                saved.getId(), req.reporterId(), reference, previousReports + 1, priority);
        return saved;
    }

    private static String abbreviate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
