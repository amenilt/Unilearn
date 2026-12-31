package com.unilearn.ms2.quiz.client;

import com.unilearn.ms2.quiz.client.dto.CourseLookupResponse;
import com.unilearn.ms2.quiz.client.dto.EnrollmentLookupResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.List;

@FeignClient(name = "MS1-COURSES")
public interface CourseClient {

    @GetMapping("/api/courses/{id}")
    CourseLookupResponse findById(
            @PathVariable("id") Long id,
            @RequestHeader("Authorization") String authorization
    );

    @GetMapping("/api/enrollments/me")
    List<EnrollmentLookupResponse> findMyEnrollments(
            @RequestHeader("Authorization") String authorization
    );
}
