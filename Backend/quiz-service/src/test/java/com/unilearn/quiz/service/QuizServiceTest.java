package com.unilearn.quiz.service;

import com.unilearn.quiz.dto.AnswerRequest;
import com.unilearn.quiz.dto.MyCourseQuizzesResponse;
import com.unilearn.quiz.dto.OptionRequest;
import com.unilearn.quiz.dto.QuestionRequest;
import com.unilearn.quiz.dto.QuizRequest;
import com.unilearn.quiz.dto.SubmitAttemptRequest;
import com.unilearn.quiz.entity.Attempt;
import com.unilearn.quiz.entity.Option;
import com.unilearn.quiz.entity.Question;
import com.unilearn.quiz.entity.Quiz;
import com.unilearn.quiz.entity.QuizStatus;
import com.unilearn.quiz.exception.ConflictException;
import com.unilearn.quiz.exception.CourseUnavailableException;
import com.unilearn.quiz.exception.DuplicateAttemptException;
import com.unilearn.quiz.exception.ResourceNotFoundException;
import com.unilearn.quiz.feignClient.CoursClient;
import com.unilearn.quiz.feignClient.CourseDto;
import com.unilearn.quiz.feignClient.EnrollmentDto;
import com.unilearn.quiz.mapper.QuizMapper;
import com.unilearn.quiz.messaging.QuizCompletedEvent;
import com.unilearn.quiz.repository.AttemptRepository;
import com.unilearn.quiz.repository.QuizRepository;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuizServiceTest {
    @Mock
    private QuizRepository quizRepository;
    @Mock
    private AttemptRepository attemptRepository;
    @Mock
    private CoursClient coursClient;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    private QuizService quizService;

    @BeforeEach
    void setUp() {
        quizService = new QuizService(quizRepository, attemptRepository, new QuizMapper(), coursClient, eventPublisher);
    }

    // ---------- passage + evenement quiz.completed ----------

    @Test
    void submitCalculatesScorePersistsAttemptAndPublishesQuizCompleted() {
        Quiz quiz = sampleQuiz();
        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));
        when(attemptRepository.existsByQuizIdAndStudentId(7L, "student-1")).thenReturn(false);
        when(attemptRepository.save(any(Attempt.class))).thenAnswer(invocation -> {
            Attempt attempt = invocation.getArgument(0);
            attempt.setId(11L);
            return attempt;
        });

        var result = quizService.submit(7L, new SubmitAttemptRequest("student-1",
                List.of(new AnswerRequest(21L, 31L), new AnswerRequest(22L, 33L))));

        assertEquals(5, result.score());
        ArgumentCaptor<QuizCompletedEvent> event = ArgumentCaptor.forClass(QuizCompletedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(11L, event.getValue().attemptId());
        assertEquals(5, event.getValue().maxScore());
        assertTrue(event.getValue().passed());
    }

    @Test
    void submitRejectsSecondAttemptWithConflictException() {
        when(quizRepository.findById(7L)).thenReturn(Optional.of(sampleQuiz()));
        when(attemptRepository.existsByQuizIdAndStudentId(7L, "student-1")).thenReturn(true);

        assertThrows(DuplicateAttemptException.class, () -> quizService.submit(7L,
                new SubmitAttemptRequest("student-1", List.of())));
        verify(attemptRepository, never()).save(any(Attempt.class));
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void submitRejectsClosedQuiz() {
        Quiz quiz = sampleQuiz();
        quiz.setStatus(QuizStatus.CLOSED);
        when(quizRepository.findById(7L)).thenReturn(Optional.of(quiz));

        assertThrows(ConflictException.class, () -> quizService.submit(7L,
                new SubmitAttemptRequest("student-1", List.of())));
        verify(attemptRepository, never()).save(any(Attempt.class));
    }

    // ---------- fonction synchrone 1 : creation ----------

    @Test
    void createRejectsQuestionWithoutExactlyOneCorrectOption() {
        QuizRequest request = new QuizRequest(1L, "Quiz", 10,
                List.of(new QuestionRequest("Q", 1, List.of(
                        new OptionRequest("A", false), new OptionRequest("B", false)))));
        assertThrows(IllegalArgumentException.class, () -> quizService.create(request));
        verify(quizRepository, never()).save(any(Quiz.class));
    }

    @Test
    void createRejectsUnknownCourseWith404() {
        when(coursClient.findById(99L)).thenThrow(notFound());
        assertThrows(ResourceNotFoundException.class, () -> quizService.create(validRequest(99L)));
        verify(quizRepository, never()).save(any(Quiz.class));
    }

    @Test
    void createRejectsDraftCourseWith409() {
        when(coursClient.findById(3L)).thenReturn(course(3L, "DRAFT"));
        assertThrows(CourseUnavailableException.class, () -> quizService.create(validRequest(3L)));
        verify(quizRepository, never()).save(any(Quiz.class));
    }

    @Test
    void createAcceptsPublishedCourse() {
        when(coursClient.findById(1L)).thenReturn(course(1L, "PUBLISHED"));
        when(quizRepository.save(any(Quiz.class))).thenAnswer(invocation -> invocation.getArgument(0));
        assertEquals("Quiz", quizService.create(validRequest(1L)).title());
    }

    // ---------- fonction synchrone 2 : quiz de mes cours ----------

    @Test
    void myCoursesShowsOnlyOpenQuizzesOfEnrolledCourses() {
        when(coursClient.findMyEnrollments()).thenReturn(List.of(new EnrollmentDto(1L, 1L, "Java", "etu-001")));
        Quiz open = sampleQuiz();
        open.setCourseId(1L);
        Quiz closed = sampleQuiz();
        closed.setId(8L);
        closed.setCourseId(1L);
        closed.setStatus(QuizStatus.CLOSED);
        when(quizRepository.findByCourseIdIn(Set.of(1L))).thenReturn(List.of(open, closed));
        when(attemptRepository.existsByQuizIdAndStudentId(7L, "etu-001")).thenReturn(true);

        List<MyCourseQuizzesResponse> result = quizService.findQuizzesOfMyCourses();

        assertEquals(1, result.size());
        assertEquals("Java", result.get(0).courseTitle());
        assertEquals(1, result.get(0).quizzes().size());
        assertTrue(result.get(0).quizzes().get(0).alreadyTaken());
    }

    // ---------- fonction asynchrone 2 : course.archived ----------

    @Test
    void closeQuizzesOfCourseIsIdempotent() {
        Quiz quiz = sampleQuiz();
        when(quizRepository.findByCourseId(1L)).thenReturn(List.of(quiz));

        assertEquals(1, quizService.closeQuizzesOfCourse(1L));
        assertTrue(quiz.isClosed());
        assertEquals(0, quizService.closeQuizzesOfCourse(1L));
    }

    @Test
    void answerKeyContainsCorrectFlagForMs5() {
        when(quizRepository.findById(7L)).thenReturn(Optional.of(sampleQuiz()));
        var questions = quizService.findAnswerKey(7L);
        assertEquals(2, questions.size());
        assertTrue(questions.get(0).options().get(0).correct());
        assertFalse(questions.get(0).options().get(1).correct());
    }

    @Test
    void resultsOfStudentGiveScoreMaxScoreAndPassedForMs5() {
        Quiz quiz = sampleQuiz();
        Attempt attempt = new Attempt();
        attempt.setId(3L);
        attempt.setStudentId("etu-001");
        attempt.setScore(5);
        attempt.setDate(java.time.LocalDateTime.now());
        attempt.setQuiz(quiz);
        when(attemptRepository.findByStudentId("etu-001")).thenReturn(List.of(attempt));

        var results = quizService.findResultsOfStudent("etu-001");

        assertEquals(1, results.size());
        assertEquals(5, results.get(0).maxScore());
        assertTrue(results.get(0).passed());
        assertEquals(1L, results.get(0).courseId());
    }

    // ---------- helpers ----------

    static FeignException.NotFound notFound() {
        Request request = Request.create(Request.HttpMethod.GET, "http://ms1-courses/api/courses/99",
                new HashMap<>(), null, StandardCharsets.UTF_8, null);
        return new FeignException.NotFound("absent", request, null, null);
    }

    static CourseDto course(Long id, String status) {
        return new CourseDto(id, "Cours " + id, "", "prof-1", status, "Info", "Java");
    }

    private QuizRequest validRequest(Long courseId) {
        return new QuizRequest(courseId, "Quiz", 10,
                List.of(new QuestionRequest("Q", 1, List.of(
                        new OptionRequest("A", true), new OptionRequest("B", false)))));
    }

    static Quiz sampleQuiz() {
        Quiz quiz = new Quiz();
        quiz.setId(7L);
        quiz.setCourseId(1L);
        quiz.setTitle("Java");
        quiz.addQuestion(question(21L, 3, 31L));
        quiz.addQuestion(question(22L, 2, 33L));
        return quiz;
    }

    private static Question question(Long id, int points, Long correctOptionId) {
        Question question = new Question();
        question.setId(id);
        question.setPoints(points);
        Option expected = new Option();
        expected.setId(correctOptionId);
        expected.setCorrect(true);
        question.addOption(expected);
        Option wrong = new Option();
        wrong.setId(correctOptionId + 1);
        wrong.setCorrect(false);
        question.addOption(wrong);
        return question;
    }
}
