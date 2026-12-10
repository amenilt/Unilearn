package tn.esprit.unilearn.reclamation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/claims/quiz-contest : contester sa note a un quiz de MS2. */
public record QuizContestRequest(
        @NotBlank String studentId,
        @NotNull Long quizId,
        @NotBlank @Size(max = 2000) String reason) {
}
