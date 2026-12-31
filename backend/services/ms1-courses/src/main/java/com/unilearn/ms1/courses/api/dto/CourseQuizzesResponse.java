package com.unilearn.ms1.courses.api.dto;

import com.unilearn.ms1.courses.client.QuizDto;

import java.util.List;

/** quizServiceAvailable = false: MS2 did not answer, so the empty list does not mean "no quiz". */
public record CourseQuizzesResponse(Long courseId, boolean quizServiceAvailable, List<QuizDto> quizzes) {
}
