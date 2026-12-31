package com.unilearn.ms2.quiz.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record SubmitQuizRequest(
        @NotEmpty List<@Valid AnswerInput> answers
) {
    public record AnswerInput(
            @NotNull @Positive Long questionId,
            @NotNull @Positive Long selectedOptionId
    ) {
    }
}
