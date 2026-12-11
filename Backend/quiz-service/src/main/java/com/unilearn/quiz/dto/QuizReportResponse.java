package com.unilearn.quiz.dto;

import java.util.List;
import java.util.Map;

/**
 * Rapport d'un quiz pour l'enseignant : donnees locales (tentatives) + MS1 (cours)
 * + MS3 (reclamations) + MS4 (forum). sources indique quels services ont repondu.
 */
public record QuizReportResponse(
        Long quizId,
        String quizTitle,
        String quizStatus,
        CourseInfo course,
        AttemptStats attempts,
        ClaimsInfo claims,
        ForumInfo forum,
        Map<String, String> sources,
        List<String> alerts
) {
    public record CourseInfo(Long id, String title, String status, String teacherId) {
    }

    public record AttemptStats(int count, int maxScore, double averageScore, int bestScore,
                               double successRatePercent, long openDisputes) {
    }

    /** null si MS3 etait indisponible. */
    public record ClaimsInfo(int pendingOnCourse, List<String> pendingSubjects) {
    }

    /** null si MS4 etait indisponible. */
    public record ForumInfo(int questionsOnCourse, int unsolvedQuestions) {
    }
}
