package tn.esprit.unilearn.reclamation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Corps de POST /api/claims/forum-report : signaler une question (ou une reponse si answerId) de MS4.
 * reason : SPAM, HARASSMENT, OFF_TOPIC, PLAGIARISM, WRONG_ANSWER.
 */
public record ForumReportRequest(
        @NotBlank String reporterId,
        @NotBlank String questionId,
        String answerId,
        @NotNull ReportReason reason,
        @Size(max = 2000) String details) {

    public enum ReportReason { SPAM, HARASSMENT, OFF_TOPIC, PLAGIARISM, WRONG_ANSWER }
}
