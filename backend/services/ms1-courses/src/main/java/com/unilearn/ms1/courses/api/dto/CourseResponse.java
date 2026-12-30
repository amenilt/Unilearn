package com.unilearn.ms1.courses.api.dto;

import com.unilearn.ms1.courses.domain.CourseStatus;

import java.time.Instant;

/**
 * "available" is read by MS3 (Reclamations) and the front: true only for a published course.
 */
public record CourseResponse(
        Long id,
        String title,
        String description,
        String teacherId,
        CourseStatus status,
        boolean available,
        Long categoryId,
        String categoryName,
        Long subjectId,
        String subjectName,
        Instant createdAt,
        Instant updatedAt
) {
}
