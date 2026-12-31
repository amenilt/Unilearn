package com.unilearn.ms2.quiz.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateQuizRequest(
        @NotNull @Positive Long courseId,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 2000) String description,
        @NotEmpty @Size(max = 50) List<@Valid QuestionInput> questions
) {
    public record QuestionInput(
            @NotBlank @Size(max = 1000) String prompt,
            @NotBlank @Size(max = 120) String topic,
            @Positive int points,
            @NotEmpty @Size(min = 2, max = 6) List<@Valid OptionInput> options
    ) {
    }

    public record OptionInput(
            @NotBlank @Size(max = 500) String text,
            boolean correct
    ) {
    }
}
