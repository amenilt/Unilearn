package com.unilearn.ms2.quiz.api.dto;

import com.unilearn.ms2.quiz.domain.Quiz;
import com.unilearn.ms2.quiz.domain.QuizQuestion;

import java.util.List;

public record QuizResponse(
        Long id,
        Long courseId,
        String title,
        String description,
        String status,
        List<QuizQuestionResponse> questions
) {

    public static QuizResponse from(Quiz quiz) {
        return new QuizResponse(
                quiz.getId(),
                quiz.getCourseId(),
                quiz.getTitle(),
                quiz.getDescription(),
                quiz.getStatus().name(),
                quiz.getQuestions().stream().map(QuizResponse::questionFrom).toList()
        );
    }

    private static QuizQuestionResponse questionFrom(QuizQuestion question) {
        return new QuizQuestionResponse(
                question.getId(),
                question.getPrompt(),
                question.getTopic(),
                question.getPoints(),
                question.getOptions().stream()
                        .map(option -> new QuizOptionResponse(option.getId(), option.getText()))
                        .toList()
        );
    }
}
