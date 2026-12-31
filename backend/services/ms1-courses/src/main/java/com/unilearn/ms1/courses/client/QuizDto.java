package com.unilearn.ms1.courses.client;

/** Part of the JSON returned by ms2-quiz. The questions are ignored on purpose. */
public record QuizDto(Long id, Long courseId, String title, int duration) {
}
