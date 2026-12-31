package com.unilearn.ms2.quiz.api.dto;

import com.unilearn.ms2.quiz.domain.QuizAttempt;

import java.time.Instant;

public record QuizAttemptResponse(
        Long attemptId,
        Long quizId,
        Long courseId,
        double scorePercent,
        int earnedPoints,
        int possiblePoints,
        Instant submittedAt
) {

    public static QuizAttemptResponse from(QuizAttempt attempt) {
        return new QuizAttemptResponse(
                attempt.getId(),
                attempt.getQuiz().getId(),
                attempt.getQuiz().getCourseId(),
                Math.round(attempt.getScorePercent() * 10.0) / 10.0,
                attempt.getEarnedPoints(),
                attempt.getPossiblePoints(),
                attempt.getSubmittedAt()
        );
    }
}
