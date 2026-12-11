package com.unilearn.quiz.dto;

import com.unilearn.quiz.entity.DisputeStatus;

import java.time.LocalDateTime;

public record DisputeResponse(Long id, Long attemptId, Long quizId, Long courseId, String studentId,
                              int score, int maxScore, String reason, Long claimId, DisputeStatus status,
                              LocalDateTime createdAt, LocalDateTime resolvedAt) {
}
