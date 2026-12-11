package com.unilearn.quiz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DisputeRequest(
        @NotBlank(message = "studentId est obligatoire") String studentId,
        @NotBlank(message = "Le motif est obligatoire")
        @Size(min = 10, max = 1000, message = "Le motif doit contenir entre 10 et 1000 caracteres")
        String reason
) {
}
