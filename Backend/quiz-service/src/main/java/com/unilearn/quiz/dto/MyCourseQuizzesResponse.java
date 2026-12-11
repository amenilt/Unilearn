package com.unilearn.quiz.dto;

import java.util.List;

/** Quiz ouverts d'un cours auquel l'etudiant est inscrit (titre du cours fourni par MS1). */
public record MyCourseQuizzesResponse(Long courseId, String courseTitle, List<QuizSummary> quizzes) {
}
