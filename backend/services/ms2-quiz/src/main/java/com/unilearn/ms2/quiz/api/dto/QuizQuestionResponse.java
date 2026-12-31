package com.unilearn.ms2.quiz.api.dto;

import java.util.List;

public record QuizQuestionResponse(
        Long id,
        String prompt,
        String topic,
        int points,
        List<QuizOptionResponse> options
) {
}
