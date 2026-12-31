package com.unilearn.ms2.quiz.api.dto;

import com.unilearn.ms2.quiz.domain.Quiz;

public record QuizSummaryResponse(
        Long id,
        Long courseId,
        String title,
        String description,
        String status,
        int questionCount
) {

    public static QuizSummaryResponse from(Quiz quiz) {
        return new QuizSummaryResponse(
                quiz.getId(),
                quiz.getCourseId(),
                quiz.getTitle(),
                quiz.getDescription(),
                quiz.getStatus().name(),
                quiz.getQuestions().size()
        );
    }
}
