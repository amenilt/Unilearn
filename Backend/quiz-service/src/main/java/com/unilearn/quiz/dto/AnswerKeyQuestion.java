package com.unilearn.quiz.dto;

import java.util.List;

/** Format attendu par MS5 (duels-service) pour GET /api/quizzes/{id}/questions. */
public record AnswerKeyQuestion(Long id, String text, int points, List<AnswerKeyOption> options) {
}
