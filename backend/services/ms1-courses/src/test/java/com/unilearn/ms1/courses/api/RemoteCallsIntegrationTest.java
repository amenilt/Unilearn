package com.unilearn.ms1.courses.api;

import com.unilearn.ms1.courses.client.QuizClient;
import com.unilearn.ms1.courses.client.QuizDto;
import com.unilearn.ms1.courses.client.StudentClient;
import com.unilearn.ms1.courses.client.StudentDto;
import com.unilearn.ms1.courses.domain.Category;
import com.unilearn.ms1.courses.domain.Course;
import com.unilearn.ms1.courses.domain.CourseStatus;
import com.unilearn.ms1.courses.domain.Enrollment;
import com.unilearn.ms1.courses.domain.Subject;
import com.unilearn.ms1.courses.repository.CategoryRepository;
import com.unilearn.ms1.courses.repository.CourseRepository;
import com.unilearn.ms1.courses.repository.EnrollmentRepository;
import com.unilearn.ms1.courses.repository.SubjectRepository;
import feign.FeignException;
import feign.Request;
import feign.RetryableException;
import feign.codec.DecodeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The other microservices are replaced by mocks: only the behaviour of MS1 is tested. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RemoteCallsIntegrationTest {

    private static final Request REQUEST = Request.create(
            Request.HttpMethod.GET, "http://ms-etudiants/api/students/etu-001", Map.of(), null, null, null);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private SubjectRepository subjectRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private EnrollmentRepository enrollmentRepository;
    @MockitoBean
    private StudentClient studentClient;
    @MockitoBean
    private QuizClient quizClient;

    private Course course;

    @BeforeEach
    void createCourse() {
        Category category = categoryRepository.save(new Category("Remote calls", null));
        Subject subject = subjectRepository.save(new Subject(category, "Feign", null));
        course = courseRepository.save(new Course(subject, "ens-010", "OpenFeign", null, CourseStatus.PUBLISHED));
    }

    @Test
    void enrollsAStudentKnownByTheStudentServiceOnlyOnce() throws Exception {
        when(studentClient.findById("etu-001")).thenReturn(student());
        enroll(course).andExpect(status().isCreated());
        enroll(course).andExpect(status().isConflict());
    }

    @Test
    void refusesAnArchivedCourse() throws Exception {
        when(studentClient.findById("etu-001")).thenReturn(student());
        course.setStatus(CourseStatus.ARCHIVED);
        enroll(course).andExpect(status().isConflict());
    }

    @Test
    void translatesRemoteErrors() throws Exception {
        when(studentClient.findById("etu-001"))
                .thenThrow(new FeignException.NotFound("not found", REQUEST, null, null))
                .thenThrow(new RetryableException(-1, "connection refused", Request.HttpMethod.GET, (Long) null, REQUEST))
                .thenThrow(new DecodeException(200, "bad json", REQUEST));

        enroll(course).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Student etu-001 was not found."));
        enroll(course).andExpect(status().isServiceUnavailable());
        enroll(course).andExpect(status().isBadGateway());
        assertThat(enrollmentRepository.existsByCourseIdAndStudentId(course.getId(), "etu-001")).isFalse();
    }

    @Test
    void showsAnEnrollmentWithItsCourseAndStudentButNotToOtherStudents() throws Exception {
        when(studentClient.findById("etu-001")).thenReturn(student());
        long id = enrollmentRepository.save(new Enrollment(course, "etu-001")).getId();

        mockMvc.perform(get("/api/enrollments/{id}", id).with(token("etu-001", "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.course.title").value("OpenFeign"))
                .andExpect(jsonPath("$.student.address.city").value("Tunis"));
        mockMvc.perform(get("/api/enrollments/{id}", id).with(token("etu-002", "STUDENT")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/enrollments/999999").with(token("etu-001", "STUDENT")))
                .andExpect(status().isNotFound());
    }

    @Test
    void listsQuizzesWithTheUserTokenAndUsesTheFallbackWhenMs2IsDown() throws Exception {
        when(quizClient.findByCourse(any())).thenAnswer(call -> {
            // same thread as the request, otherwise the Feign interceptor would find no token
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
            return List.of(new QuizDto(1L, course.getId(), "Quiz 1", 10));
        }).thenThrow(new RetryableException(-1, "connection refused", Request.HttpMethod.GET, (Long) null, REQUEST));

        mockMvc.perform(get("/api/courses/{id}/quizzes", course.getId()).with(token("etu-001", "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quizServiceAvailable").value(true))
                .andExpect(jsonPath("$.quizzes[0].title").value("Quiz 1"));
        mockMvc.perform(get("/api/courses/{id}/quizzes", course.getId()).with(token("etu-001", "STUDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quizServiceAvailable").value(false))
                .andExpect(jsonPath("$.quizzes").isEmpty());
    }

    private ResultActions enroll(Course target) throws Exception {
        return mockMvc.perform(post("/api/courses/{id}/enrollments", target.getId()).with(token("etu-001", "STUDENT")));
    }

    private static StudentDto student() {
        return new StudentDto("etu-001", "Mohamed", "Rhouma", "mohamed.rhouma@esprit.tn",
                new StudentDto.AddressDto("Avenue Habib Bourguiba", "Tunis", "1001"));
    }

    private static JwtRequestPostProcessor token(String username, String role) {
        return jwt().jwt(jwt -> jwt.claim("preferred_username", username))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
