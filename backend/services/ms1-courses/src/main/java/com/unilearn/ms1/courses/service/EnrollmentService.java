package com.unilearn.ms1.courses.service;

import feign.FeignException;
import com.unilearn.ms1.courses.api.dto.EnrollmentDetailsResponse;
import com.unilearn.ms1.courses.api.dto.EnrollmentResponse;
import com.unilearn.ms1.courses.client.StudentClient;
import com.unilearn.ms1.courses.client.StudentDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Enrollments that need another microservice. A student belongs to ms-etudiants, so MS1 only stores its id
 * and asks for the rest with OpenFeign. No @Transactional here: no database connection is held during the HTTP call.
 */
@Service
public class EnrollmentService {

    private final CourseService courseService;
    private final StudentClient studentClient;
    private final boolean verifyStudents;

    public EnrollmentService(
            CourseService courseService,
            StudentClient studentClient,
            @Value("${unilearn.verify-students:true}") boolean verifyStudents
    ) {
        this.courseService = courseService;
        this.studentClient = studentClient;
        this.verifyStudents = verifyStudents;
    }

    /** 404: unknown student or course. 409: course not published or already enrolled. 503: ms-etudiants is down. */
    public EnrollmentResponse enroll(Long courseId, String studentId) {
        if (verifyStudents) {
            getStudent(studentId);
        }
        return courseService.enroll(courseId, studentId);
    }

    public EnrollmentDetailsResponse findDetails(Long id, String userId, boolean administrator) {
        CourseService.EnrollmentWithCourse enrollment = courseService.findEnrollment(id, userId, administrator);
        StudentDto student = getStudent(enrollment.studentId());
        return new EnrollmentDetailsResponse(enrollment.id(), enrollment.enrolledAt(), enrollment.course(), student);
    }

    private StudentDto getStudent(String studentId) {
        try {
            return studentClient.findById(studentId);
        } catch (FeignException.NotFound exception) {
            throw new ResourceNotFoundException("Student " + studentId + " was not found.");
        }
    }
}
