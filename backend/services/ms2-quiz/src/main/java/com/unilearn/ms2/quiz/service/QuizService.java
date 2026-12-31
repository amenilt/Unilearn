package com.unilearn.ms2.quiz.service;

import com.unilearn.ms2.quiz.api.dto.CreateQuizRequest;
import com.unilearn.ms2.quiz.api.dto.CourseQuizInsightResponse;
import com.unilearn.ms2.quiz.api.dto.QuizAttemptResponse;
import com.unilearn.ms2.quiz.api.dto.QuizResponse;
import com.unilearn.ms2.quiz.api.dto.QuizSummaryResponse;
import com.unilearn.ms2.quiz.api.dto.SubmitQuizRequest;
import com.unilearn.ms2.quiz.client.CourseClient;
import com.unilearn.ms2.quiz.client.dto.EnrollmentLookupResponse;
import com.unilearn.ms2.quiz.domain.Quiz;
import com.unilearn.ms2.quiz.domain.QuizAttempt;
import com.unilearn.ms2.quiz.domain.QuizAttemptAnswer;
import com.unilearn.ms2.quiz.domain.QuizOption;
import com.unilearn.ms2.quiz.domain.QuizQuestion;
import com.unilearn.ms2.quiz.domain.QuizStatus;
import com.unilearn.ms2.quiz.repository.QuizAttemptRepository;
import com.unilearn.ms2.quiz.repository.QuizRepository;
import feign.FeignException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Service
public class QuizService {

    private final QuizRepository quizRepository;
    private final QuizAttemptRepository attemptRepository;
    private final CourseClient courseClient;

    public QuizService(
            QuizRepository quizRepository,
            QuizAttemptRepository attemptRepository,
            CourseClient courseClient
    ) {
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
        this.courseClient = courseClient;
    }

    @Transactional
    public QuizResponse create(CreateQuizRequest request, String createdBy, String authorization) {
        try {
            courseClient.findById(request.courseId(), authorization);
        } catch (FeignException.NotFound exception) {
            throw new ResourceNotFoundException("Course " + request.courseId() + " was not found in MS1.");
        }

        Quiz quiz = new Quiz(
                request.courseId(),
                request.title().trim(),
                request.description() == null ? null : request.description().trim(),
                createdBy
        );
        int displayOrder = 1;
        for (CreateQuizRequest.QuestionInput questionInput : request.questions()) {
            long correctCount = questionInput.options().stream()
                    .filter(CreateQuizRequest.OptionInput::correct)
                    .count();
            if (correctCount != 1) {
                throw new InvalidQuizRequestException(
                        "Each question must have exactly one correct option."
                );
            }

            QuizQuestion question = new QuizQuestion(
                    questionInput.prompt().trim(),
                    questionInput.topic().trim(),
                    questionInput.points(),
                    displayOrder++
            );
            for (CreateQuizRequest.OptionInput optionInput : questionInput.options()) {
                question.addOption(new QuizOption(optionInput.text().trim(), optionInput.correct()));
            }
            quiz.addQuestion(question);
        }
        return QuizResponse.from(quizRepository.saveAndFlush(quiz));
    }

    @Transactional(readOnly = true)
    public List<QuizSummaryResponse> findAll(
            Long courseId,
            String subjectId,
            boolean staff,
            String authorization
    ) {
        List<Quiz> quizzes;
        if (staff) {
            quizzes = courseId == null
                    ? quizRepository.findAllByCreatedByOrderByIdAsc(subjectId)
                    : findQuizzesForCourse(courseId, authorization);
        } else {
            if (courseId == null) {
                throw new InvalidQuizRequestException("courseId is required when listing quizzes as a student.");
            }
            quizzes = findPublishedQuizzesForCourse(courseId, authorization);
        }
        return quizzes.stream().map(QuizSummaryResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public QuizResponse findById(Long id, boolean staff) {
        Quiz quiz = getQuiz(id);
        if (!staff && quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Quiz " + id + " was not found.");
        }
        return QuizResponse.from(quiz);
    }

    @Transactional
    public QuizResponse publish(Long id, String subjectId, boolean admin) {
        Quiz quiz = getQuiz(id);
        if (!admin && !quiz.getCreatedBy().equals(subjectId)) {
            throw new ForbiddenOperationException("Only the quiz author or an admin can publish this quiz.");
        }
        if (quiz.getStatus() == QuizStatus.PUBLISHED) {
            throw new ConflictException("Quiz is already published.");
        }
        quiz.publish();
        return QuizResponse.from(quizRepository.save(quiz));
    }

    @Transactional
    public QuizAttemptResponse submit(
            Long id,
            String studentId,
            String authorization,
            SubmitQuizRequest request
    ) {
        Quiz quiz = getQuiz(id);
        if (quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Published quiz " + id + " was not found.");
        }
        boolean enrolled = courseClient.findMyEnrollments(authorization).stream()
                .map(EnrollmentLookupResponse::courseId)
                .anyMatch(quiz.getCourseId()::equals);
        if (!enrolled) {
            throw new ForbiddenOperationException("Student enrollment in this course is required to submit a quiz.");
        }

        Map<Long, Long> selectedOptions = new HashMap<>();
        for (SubmitQuizRequest.AnswerInput answer : request.answers()) {
            if (selectedOptions.put(answer.questionId(), answer.selectedOptionId()) != null) {
                throw new InvalidQuizRequestException("A question can only be answered once.");
            }
        }

        Set<Long> questionIds = new HashSet<>();
        int possiblePoints = quiz.getQuestions().stream().mapToInt(QuizQuestion::getPoints).sum();
        int earnedPoints = 0;
        List<QuizAttemptAnswer> answers = new ArrayList<>();
        for (QuizQuestion question : quiz.getQuestions()) {
            questionIds.add(question.getId());
            Long selectedOptionId = selectedOptions.get(question.getId());
            if (selectedOptionId == null) {
                throw new InvalidQuizRequestException("An answer is required for every question.");
            }
            QuizOption selectedOption = question.getOptions().stream()
                    .filter(option -> option.getId().equals(selectedOptionId))
                    .findFirst()
                    .orElseThrow(() -> new InvalidQuizRequestException(
                            "The selected option does not belong to question " + question.getId() + "."
                    ));
            int pointsAwarded = selectedOption.isCorrect() ? question.getPoints() : 0;
            earnedPoints += pointsAwarded;
            answers.add(new QuizAttemptAnswer(
                    question,
                    selectedOptionId,
                    selectedOption.isCorrect(),
                    pointsAwarded
            ));
        }
        if (!questionIds.equals(selectedOptions.keySet())) {
            throw new InvalidQuizRequestException("Submission contains a question that is not part of this quiz.");
        }

        QuizAttempt attempt = new QuizAttempt(quiz, studentId, earnedPoints, possiblePoints);
        answers.forEach(attempt::addAnswer);
        return QuizAttemptResponse.from(attemptRepository.saveAndFlush(attempt));
    }

    @Transactional(readOnly = true)
    public List<QuizAttemptResponse> results(Long quizId, String subjectId, boolean admin) {
        Quiz quiz = getQuiz(quizId);
        if (!admin && !quiz.getCreatedBy().equals(subjectId)) {
            throw new ForbiddenOperationException("Only the quiz author or an admin can read all results.");
        }
        return attemptRepository.findAllByQuizIdOrderBySubmittedAtDesc(quizId).stream()
                .map(QuizAttemptResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CourseQuizInsightResponse> insightsForStudent(String studentId, Long courseId) {
        Map<Long, List<QuizAttempt>> byCourse = new TreeMap<>();
        for (QuizAttempt attempt : attemptRepository.findAllByStudentIdOrderBySubmittedAtAsc(studentId)) {
            Long currentCourseId = attempt.getQuiz().getCourseId();
            if (courseId == null || courseId.equals(currentCourseId)) {
                byCourse.computeIfAbsent(currentCourseId, ignored -> new ArrayList<>()).add(attempt);
            }
        }

        return byCourse.entrySet().stream()
                .map(entry -> insight(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static CourseQuizInsightResponse insight(Long courseId, List<QuizAttempt> attempts) {
        double average = attempts.stream().mapToDouble(QuizAttempt::getScorePercent).average().orElse(0);
        QuizAttempt latest = attempts.get(attempts.size() - 1);
        double best = attempts.stream().mapToDouble(QuizAttempt::getScorePercent).max().orElse(0);

        Map<String, Integer> incorrectByTopic = new LinkedHashMap<>();
        for (QuizAttempt attempt : attempts) {
            for (QuizAttemptAnswer answer : attempt.getAnswers()) {
                if (!answer.isCorrect()) {
                    incorrectByTopic.merge(answer.getQuestion().getTopic(), 1, Integer::sum);
                }
            }
        }
        List<String> weakTopics = incorrectByTopic.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER)))
                .limit(3)
                .map(Map.Entry::getKey)
                .toList();

        return new CourseQuizInsightResponse(
                courseId,
                attempts.size(),
                round(average),
                round(latest.getScorePercent()),
                round(best),
                weakTopics,
                latest.getSubmittedAt()
        );
    }

    private Quiz getQuiz(Long id) {
        return quizRepository.findWithQuestionsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz " + id + " was not found."));
    }

    private List<Quiz> findQuizzesForCourse(Long courseId, String authorization) {
        validateCourseExists(courseId, authorization);
        return quizRepository.findAllByCourseIdOrderByIdAsc(courseId);
    }

    private List<Quiz> findPublishedQuizzesForCourse(Long courseId, String authorization) {
        validateCourseExists(courseId, authorization);
        return quizRepository.findAllByCourseIdAndStatusOrderByIdAsc(courseId, QuizStatus.PUBLISHED);
    }

    private void validateCourseExists(Long courseId, String authorization) {
        try {
            courseClient.findById(courseId, authorization);
        } catch (FeignException.NotFound exception) {
            throw new ResourceNotFoundException("Course " + courseId + " was not found in MS1.");
        }
    }

    private static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
