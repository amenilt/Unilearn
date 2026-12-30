package tn.esprit.unilearn.reclamation.dto.remote;

import java.time.LocalDateTime;

/** DTO distant : GET /api/quizzes/results?studentId=... de MS2 Quiz (une ligne par tentative). */
public record StudentResultDto(Long attemptId, Long quizId, String quizTitle, Long courseId,
                               int score, int maxScore, boolean passed, LocalDateTime date) {

    /** Meme forme qu'une tentative de /api/quizzes/{id}/results, pour reutiliser les regles existantes. */
    public AttemptDto toAttempt(String studentId) {
        return new AttemptDto(attemptId, studentId, score, date);
    }
}
