package com.unilearn.quiz.service;

import com.unilearn.quiz.dto.AnswerKeyOption;
import com.unilearn.quiz.dto.AnswerKeyQuestion;
import com.unilearn.quiz.dto.AttemptResponse;
import com.unilearn.quiz.dto.MyCourseQuizzesResponse;
import com.unilearn.quiz.dto.QuestionRequest;
import com.unilearn.quiz.dto.QuizRequest;
import com.unilearn.quiz.dto.QuizResponse;
import com.unilearn.quiz.dto.QuizSummary;
import com.unilearn.quiz.dto.StudentResultResponse;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class QuizService {
    /** Seuil de reussite : 50 % des points. */
    static final double PASS_RATIO = 0.5;

    private final QuizRepository quizRepository;
    private final AttemptRepository attemptRepository;
    private final QuizMapper quizMapper;
    private final CoursClient coursClient;
    private final ApplicationEventPublisher eventPublisher;

    public QuizService(QuizRepository quizRepository, AttemptRepository attemptRepository, QuizMapper quizMapper,
                       CoursClient coursClient, ApplicationEventPublisher eventPublisher) {
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
        this.quizMapper = quizMapper;
        this.coursClient = coursClient;
        this.eventPublisher = eventPublisher;
    }

    // =====================================================================
    // Fonction synchrone n°1 (MS2 -> MS1) : creer un quiz sur un cours publie
    // =====================================================================

    /**
     * Regles : le cours doit exister dans MS1 (404) et etre PUBLISHED (409).
     * Un quiz sur un brouillon ou un cours archive n'aurait aucun etudiant pour le passer.
     */
    public QuizResponse create(QuizRequest request) {
        validateCorrectOptions(request.questions());
        checkCourseAcceptsQuiz(request.courseId());
        return quizMapper.toResponse(quizRepository.save(quizMapper.toEntity(request)));
    }

    @Transactional(readOnly = true)
    public List<QuizResponse> findAll(Long courseId) {
        List<Quiz> quizzes = courseId == null ? quizRepository.findAll() : quizRepository.findByCourseId(courseId);
        return quizzes.stream().map(quizMapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public QuizResponse findById(Long id) {
        return quizMapper.toResponse(getQuiz(id));
    }

    public QuizResponse update(Long id, QuizRequest request) {
        validateCorrectOptions(request.questions());
        Quiz quiz = getQuiz(id);
        if (!request.courseId().equals(quiz.getCourseId())) {
            checkCourseAcceptsQuiz(request.courseId());
        }
        quiz.setCourseId(request.courseId());
        quiz.setTitle(request.title());
        quiz.setDuration(request.duration());
        Quiz replacement = quizMapper.toEntity(request);
        quiz.replaceQuestions(replacement.getQuestions());
        return quizMapper.toResponse(quizRepository.save(quiz));
    }

    public void delete(Long id) {
        quizRepository.delete(getQuiz(id));
    }

    public QuizResponse addQuestion(Long quizId, QuestionRequest request) {
        validateCorrectOptions(List.of(request));
        Quiz quiz = getQuiz(quizId);
        quiz.addQuestion(quizMapper.toEntity(request));
        return quizMapper.toResponse(quizRepository.save(quiz));
    }

    // =====================================================================
    // Fonction synchrone n°2 (MS2 -> MS1) : les quiz de mes cours
    // =====================================================================

    /**
     * MS1 renvoie les inscriptions de l'etudiant (identifie par son jeton) ;
     * MS2 ne montre que les quiz OUVERTS de ces cours, et signale ceux deja passes.
     */
    @Transactional(readOnly = true)
    public List<MyCourseQuizzesResponse> findQuizzesOfMyCourses() {
        List<EnrollmentDto> enrollments = coursClient.findMyEnrollments();
        if (enrollments.isEmpty()) {
            return List.of();
        }
        Map<Long, EnrollmentDto> byCourse = enrollments.stream()
                .collect(Collectors.toMap(EnrollmentDto::courseId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        String studentId = enrollments.get(0).studentId();

        Map<Long, List<Quiz>> quizzesByCourse = quizRepository.findByCourseIdIn(byCourse.keySet()).stream()
                .filter(quiz -> !quiz.isClosed())
                .collect(Collectors.groupingBy(Quiz::getCourseId));

        return byCourse.values().stream()
                .map(enrollment -> new MyCourseQuizzesResponse(enrollment.courseId(), enrollment.courseTitle(),
                        quizzesByCourse.getOrDefault(enrollment.courseId(), List.of()).stream()
                                .map(quiz -> new QuizSummary(quiz.getId(), quiz.getTitle(), quiz.getDuration(),
                                        quiz.getQuestions().size(), maxScore(quiz),
                                        studentId != null && attemptRepository.existsByQuizIdAndStudentId(quiz.getId(), studentId)))
                                .toList()))
                .toList();
    }

    // =====================================================================
    // Passage d'un quiz + publication asynchrone de quiz.completed
    // =====================================================================

    public AttemptResponse submit(Long quizId, SubmitAttemptRequest request) {
        Quiz quiz = getQuiz(quizId);
        if (quiz.isClosed()) {
            throw new ConflictException("Le quiz " + quizId + " est ferme : son cours a ete archive");
        }
        if (attemptRepository.existsByQuizIdAndStudentId(quizId, request.studentId())) {
            throw new DuplicateAttemptException("Cet étudiant a déjà passé ce quiz");
        }

        Map<Long, Question> questions = quiz.getQuestions().stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        Map<Long, Long> answers = request.answers().stream().collect(Collectors.toMap(
                answer -> answer.questionId(),
                answer -> answer.optionId(),
                (first, duplicate) -> {
                    throw new IllegalArgumentException("Une seule réponse est autorisée par question");
                }));

        int score = 0;
        for (Map.Entry<Long, Long> answer : answers.entrySet()) {
            Question question = questions.get(answer.getKey());
            if (question == null) {
                throw new ResourceNotFoundException("Question " + answer.getKey() + " introuvable dans ce quiz");
            }
            Option option = question.getOptions().stream()
                    .filter(candidate -> candidate.getId().equals(answer.getValue()))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Option " + answer.getValue() + " introuvable pour cette question"));
            if (option.isCorrect()) {
                score += question.getPoints();
            }
        }

        Attempt attempt = new Attempt();
        attempt.setStudentId(request.studentId());
        attempt.setScore(score);
        attempt.setDate(LocalDateTime.now());
        attempt.setQuiz(quiz);
        Attempt saved = attemptRepository.save(attempt);

        int maxScore = maxScore(quiz);
        // publie sur RabbitMQ apres le commit (QuizEventPublisher)
        eventPublisher.publishEvent(new QuizCompletedEvent(UUID.randomUUID().toString(), saved.getId(), quiz.getId(),
                quiz.getCourseId(), saved.getStudentId(), score, maxScore, isPassed(score, maxScore), Instant.now()));

        return new AttemptResponse(saved.getId(), saved.getStudentId(), saved.getScore(), saved.getDate());
    }

    @Transactional(readOnly = true)
    public List<AttemptResponse> findResults(Long quizId) {
        getQuiz(quizId);
        return attemptRepository.findByQuizIdOrderByDateDesc(quizId).stream()
                .map(attempt -> new AttemptResponse(attempt.getId(), attempt.getStudentId(),
                        attempt.getScore(), attempt.getDate()))
                .toList();
    }

    /** Appel entrant de MS5 (profil joueur) : toutes les tentatives d'un etudiant, la plus recente d'abord. */
    @Transactional(readOnly = true)
    public List<StudentResultResponse> findResultsOfStudent(String studentId) {
        return attemptRepository.findByStudentId(studentId).stream()
                .sorted((a, b) -> b.getDate().compareTo(a.getDate()))
                .map(attempt -> {
                    Quiz quiz = attempt.getQuiz();
                    int max = maxScore(quiz);
                    return new StudentResultResponse(attempt.getId(), quiz.getId(), quiz.getTitle(), quiz.getCourseId(),
                            attempt.getScore(), max, isPassed(attempt.getScore(), max), attempt.getDate());
                })
                .toList();
    }

    // =====================================================================
    // Appel entrant de MS5 (duels) : questions AVEC le corrige
    // =====================================================================

    /** Reserve aux appels internes service a service : la gateway bloque ce chemin (403). */
    @Transactional(readOnly = true)
    public List<AnswerKeyQuestion> findAnswerKey(Long quizId) {
        Quiz quiz = getQuiz(quizId);
        return quiz.getQuestions().stream()
                .map(question -> new AnswerKeyQuestion(question.getId(), question.getText(), question.getPoints(),
                        question.getOptions().stream()
                                .map(option -> new AnswerKeyOption(option.getId(), option.getText(), option.isCorrect()))
                                .toList()))
                .toList();
    }

    // =====================================================================
    // Utilise par la fonction asynchrone course.archived
    // =====================================================================

    /** Ferme les quiz encore ouverts du cours. Renvoie le nombre de quiz fermes (0 si deja fait). */
    public int closeQuizzesOfCourse(Long courseId) {
        List<Quiz> open = quizRepository.findByCourseId(courseId).stream()
                .filter(quiz -> !quiz.isClosed())
                .toList();
        open.forEach(quiz -> quiz.setStatus(QuizStatus.CLOSED));
        quizRepository.saveAll(open);
        return open.size();
    }

    // =====================================================================

    static int maxScore(Quiz quiz) {
        return quiz.getQuestions().stream().mapToInt(Question::getPoints).sum();
    }

    static boolean isPassed(int score, int maxScore) {
        return maxScore > 0 && score >= maxScore * PASS_RATIO;
    }

    Quiz getQuiz(Long id) {
        return quizRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz " + id + " introuvable"));
    }

    /** Regle 1 : le cours existe dans MS1 (404). Regle 2 : il est publie (409). */
    private void checkCourseAcceptsQuiz(Long courseId) {
        CourseDto course = fetchCourse(courseId);
        if (!course.isPublished()) {
            throw new CourseUnavailableException("Le cours " + courseId + " est " + course.status()
                    + " : un quiz ne peut etre cree que sur un cours PUBLISHED");
        }
    }

    private CourseDto fetchCourse(Long courseId) {
        try {
            return coursClient.findById(courseId);
        } catch (FeignException.NotFound exception) {
            throw new ResourceNotFoundException("Cours " + courseId + " introuvable dans MS1");
        }
    }

    private void validateCorrectOptions(List<QuestionRequest> questions) {
        for (QuestionRequest question : questions) {
            long correctCount = question.options().stream().filter(option -> option.correct()).count();
            if (correctCount != 1) {
                throw new IllegalArgumentException("Chaque question doit avoir exactement une option correcte");
            }
        }
    }
}
