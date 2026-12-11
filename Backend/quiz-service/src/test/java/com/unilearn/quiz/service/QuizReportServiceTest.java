package com.unilearn.quiz.service;

import com.unilearn.quiz.entity.Attempt;
import com.unilearn.quiz.entity.Quiz;
import com.unilearn.quiz.feignClient.ClaimDto;
import com.unilearn.quiz.feignClient.CoursClient;
import com.unilearn.quiz.feignClient.ForumClient;
import com.unilearn.quiz.feignClient.ForumQuestionDto;
import com.unilearn.quiz.feignClient.ReclamationClient;
import com.unilearn.quiz.repository.AttemptRepository;
import com.unilearn.quiz.repository.QuizRepository;
import com.unilearn.quiz.repository.ScoreDisputeRepository;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizReportServiceTest {
    @Mock
    private QuizRepository quizRepository;
    @Mock
    private AttemptRepository attemptRepository;
    @Mock
    private ScoreDisputeRepository disputeRepository;
    @Mock
    private CoursClient coursClient;
    @Mock
    private ReclamationClient reclamationClient;
    @Mock
    private ForumClient forumClient;
    private QuizReportService service;

    @BeforeEach
    void setUp() {
        service = new QuizReportService(quizRepository, attemptRepository, disputeRepository,
                coursClient, reclamationClient, forumClient);
    }

    @Test
    void reportCombinesThreeServicesAndRaisesAlerts() {
        Quiz quiz = QuizServiceTest.sampleQuiz(); // 5 points, reussite a 3
        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));
        when(coursClient.findById(1L)).thenReturn(QuizServiceTest.course(1L, "PUBLISHED"));
        when(attemptRepository.findByQuizId(7L)).thenReturn(List.of(attempt(5), attempt(1), attempt(0), attempt(2)));
        when(reclamationClient.findAll()).thenReturn(List.of(
                new ClaimDto(1L, "e", 1L, "Video illisible", "OPEN"),
                new ClaimDto(2L, "e", 1L, "Deja traitee", "RESOLVED"),
                new ClaimDto(3L, "e", 2L, "Autre cours", "OPEN")));
        when(forumClient.findByCourse(1L)).thenReturn(List.of(
                new ForumQuestionDto("q1", 1L, "A", true), new ForumQuestionDto("q2", 1L, "B", false)));

        var report = service.report(7L);

        assertEquals(4, report.attempts().count());
        assertEquals(25.0, report.attempts().successRatePercent());
        assertEquals(1, report.claims().pendingOnCourse());
        assertEquals(1, report.forum().unsolvedQuestions());
        assertEquals("UP", report.sources().get("ms4-forum"));
        assertTrue(report.alerts().stream().anyMatch(alert -> alert.startsWith("Taux de reussite")));
    }

    @Test
    void reportIsDegradedWhenMs3AndMs4AreDown() {
        Quiz quiz = QuizServiceTest.sampleQuiz();
        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));
        when(coursClient.findById(1L)).thenReturn(QuizServiceTest.course(1L, "PUBLISHED"));
        when(attemptRepository.findByQuizId(7L)).thenReturn(List.of());
        when(reclamationClient.findAll()).thenThrow(unavailable("http://ms3-reclamations/api/claims"));
        when(forumClient.findByCourse(1L)).thenThrow(unavailable("http://ms4-forum/api/questions"));

        var report = service.report(7L);

        assertNull(report.claims());
        assertNull(report.forum());
        assertEquals("UNAVAILABLE", report.sources().get("ms3-reclamations"));
        assertEquals("UNAVAILABLE", report.sources().get("ms4-forum"));
    }

    private Attempt attempt(int score) {
        Attempt attempt = new Attempt();
        attempt.setScore(score);
        attempt.setStudentId("e" + score);
        return attempt;
    }

    private FeignException unavailable(String url) {
        Request request = Request.create(Request.HttpMethod.GET, url, new HashMap<>(), null, StandardCharsets.UTF_8, null);
        return new FeignException.ServiceUnavailable("Load balancer does not contain an instance", request, null, null);
    }
}
