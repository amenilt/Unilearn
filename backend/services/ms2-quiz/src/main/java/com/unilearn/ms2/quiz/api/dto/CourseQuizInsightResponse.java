package com.unilearn.ms2.quiz.api.dto;

import java.time.Instant;
import java.util.List;

public record CourseQuizInsightResponse(
        Long courseId,
        int attemptCount,
        double averageScorePercent,
        double latestScorePercent,
        double bestScorePercent,
        List<String> weakTopics,
        Instant lastAttemptAt
) {
}
