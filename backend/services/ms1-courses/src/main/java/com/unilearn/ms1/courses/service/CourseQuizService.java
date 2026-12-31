package com.unilearn.ms1.courses.service;

import com.unilearn.ms1.courses.api.dto.CourseQuizzesResponse;
import com.unilearn.ms1.courses.client.QuizClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/** Quizzes of a course, read from MS2. They are optional: if MS2 is down, a fallback answers instead of an error. */
@Service
public class CourseQuizService {

    private static final Logger log = LoggerFactory.getLogger(CourseQuizService.class);

    private final CourseService courseService;
    private final QuizClient quizClient;
    private final CircuitBreaker circuitBreaker;

    public CourseQuizService(
            CourseService courseService,
            QuizClient quizClient,
            CircuitBreakerFactory<?, ?> circuitBreakerFactory
    ) {
        this.courseService = courseService;
        this.quizClient = quizClient;
        this.circuitBreaker = circuitBreakerFactory.create("ms2-quiz");
    }

    public CourseQuizzesResponse findQuizzes(Long courseId, String userId, boolean teacher, boolean administrator) {
        courseService.findById(courseId, userId, teacher, administrator); // 404 if the course is not visible
        return circuitBreaker.run(
                () -> new CourseQuizzesResponse(courseId, true, quizClient.findByCourse(courseId)),
                failure -> {
                    log.warn("MS2 Quiz is unavailable: {}", failure.toString());
                    return new CourseQuizzesResponse(courseId, false, List.of());
                }
        );
    }
}
