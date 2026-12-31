package com.unilearn.ms1.courses.messaging;

import com.unilearn.ms1.courses.api.dto.CourseUpdateRequest;
import com.unilearn.ms1.courses.domain.Category;
import com.unilearn.ms1.courses.domain.Course;
import com.unilearn.ms1.courses.domain.CourseStatus;
import com.unilearn.ms1.courses.domain.Subject;
import com.unilearn.ms1.courses.repository.CategoryRepository;
import com.unilearn.ms1.courses.repository.CourseRepository;
import com.unilearn.ms1.courses.repository.SubjectRepository;
import com.unilearn.ms1.courses.service.CourseService;
import com.unilearn.ms1.courses.service.ForbiddenOperationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** RabbitMQ is replaced by a mock. No @Transactional: the message only leaves after a real commit. */
@SpringBootTest
@ActiveProfiles("test")
class CourseEventsIntegrationTest {

    @Autowired
    private CourseService courseService;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private SubjectRepository subjectRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    private Category category;
    private Subject subject;
    private Course course;

    @BeforeEach
    void createDraft() {
        category = categoryRepository.save(new Category("Messaging", null));
        subject = subjectRepository.save(new Subject(category, "RabbitMQ", null));
        course = courseRepository.save(new Course(subject, "ens-010", "AMQP", null, CourseStatus.DRAFT));
    }

    @AfterEach
    void cleanUp() {
        courseRepository.deleteById(course.getId());
        subjectRepository.deleteById(subject.getId());
        categoryRepository.deleteById(category.getId());
    }

    @Test
    void announcesPublicationAndArchivingOnlyWhenTheStatusChanges() {
        changeStatus(CourseStatus.PUBLISHED, "ens-010");
        changeStatus(CourseStatus.PUBLISHED, "ens-010");
        changeStatus(CourseStatus.ARCHIVED, "ens-010");

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq("unilearn.events"), eq("course.published"), event.capture());
        verify(rabbitTemplate).convertAndSend(eq("unilearn.events"), eq("course.archived"), any(Object.class));
        verify(rabbitTemplate, times(2)).convertAndSend(anyString(), anyString(), any(Object.class));
        assertThat(event.getValue()).isInstanceOfSatisfying(CourseEvent.class, sent -> {
            assertThat(sent.courseId()).isEqualTo(course.getId());
            assertThat(sent.title()).isEqualTo("AMQP");
        });
    }

    @Test
    void announcesNothingWhenTheChangeIsNotSaved() {
        assertThatThrownBy(() -> changeStatus(CourseStatus.PUBLISHED, "ens-999"))
                .isInstanceOf(ForbiddenOperationException.class);
        transactionTemplate.executeWithoutResult(transaction -> {
            changeStatus(CourseStatus.PUBLISHED, "ens-010");
            transaction.setRollbackOnly();
        });
        verify(rabbitTemplate, never()).convertAndSend(anyString(), anyString(), any(Object.class));
    }

    @Test
    void updatesTheCourseEvenIfRabbitMqIsStopped() {
        doThrow(new AmqpException("connection refused"))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        changeStatus(CourseStatus.PUBLISHED, "ens-010");

        assertThat(courseRepository.findById(course.getId()).orElseThrow().getStatus()).isEqualTo(CourseStatus.PUBLISHED);
    }

    private void changeStatus(CourseStatus status, String teacherId) {
        courseService.update(course.getId(), new CourseUpdateRequest("AMQP", null, subject.getId(), status), teacherId, false);
    }
}
