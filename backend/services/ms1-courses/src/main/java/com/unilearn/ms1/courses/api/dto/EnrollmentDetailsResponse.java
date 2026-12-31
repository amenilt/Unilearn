package com.unilearn.ms1.courses.api.dto;

import com.unilearn.ms1.courses.client.StudentDto;

import java.time.Instant;

/** Enrollment + course (MS1 database) + student (Feign call to ms-etudiants). */
public record EnrollmentDetailsResponse(Long id, Instant enrolledAt, CourseResponse course, StudentDto student) {
}
