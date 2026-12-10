package tn.esprit.unilearn.reclamation.dto.remote;

import java.time.LocalDateTime;

/** DTO distant : un element de GET /api/quizzes/{id}/results de MS2 Quiz. */
public record AttemptDto(Long id, String studentId, int score, LocalDateTime date) {
}
