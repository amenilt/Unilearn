package com.unilearn.quiz.dto;

import com.unilearn.quiz.feignClient.CourseDto;

/** Quiz enrichi avec le cours récupéré chez COURS-SERVICE (appel Feign). */
public record QuizDetailsResponse(QuizResponse quiz, CourseDto course) {
}
