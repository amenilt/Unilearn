package com.unilearn.quiz.messaging;

import java.time.Instant;

/**
 * Evenement publie apres chaque tentative enregistree (cle quiz.completed).
 * eventId permet aux consommateurs (MS5) d'ignorer un doublon : traitement idempotent.
 */
public record QuizCompletedEvent(String eventId, Long attemptId, Long quizId, Long courseId, String studentId,
                                 int score, int maxScore, boolean passed, Instant occurredAt) {
}
