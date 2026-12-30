package com.unilearn.quiz.feignClient;

/** DTO distant : une inscription renvoyee par MS1 (GET /api/enrollments/me). */
public record EnrollmentDto(Long id, Long courseId, String courseTitle, String studentId) {
}
