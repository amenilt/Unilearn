package com.unilearn.quiz.service;

import com.unilearn.quiz.dto.QuizReportResponse;
import com.unilearn.quiz.dto.QuizReportResponse.AttemptStats;
import com.unilearn.quiz.dto.QuizReportResponse.ClaimsInfo;
import com.unilearn.quiz.dto.QuizReportResponse.CourseInfo;
import com.unilearn.quiz.dto.QuizReportResponse.ForumInfo;
import com.unilearn.quiz.entity.Attempt;
import com.unilearn.quiz.entity.DisputeStatus;
import com.unilearn.quiz.entity.Quiz;
import com.unilearn.quiz.exception.ResourceNotFoundException;
import com.unilearn.quiz.feignClient.ClaimDto;
import com.unilearn.quiz.feignClient.CoursClient;
import com.unilearn.quiz.feignClient.CourseDto;
import com.unilearn.quiz.feignClient.ForumClient;
import com.unilearn.quiz.feignClient.ForumQuestionDto;
import com.unilearn.quiz.feignClient.ReclamationClient;
import com.unilearn.quiz.repository.AttemptRepository;
import com.unilearn.quiz.repository.QuizRepository;
import com.unilearn.quiz.repository.ScoreDisputeRepository;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Fonction synchrone n°4 (MS2 -> MS1 + MS3 + MS4) : rapport d'un quiz pour l'enseignant.
 * MS1 est obligatoire (le rapport n'a pas de sens sans le cours). MS3 et MS4 sont facultatifs :
 * s'ils ne repondent pas, le rapport est renvoye en mode degrade et "sources" le dit.
 */
@Service
@Transactional(readOnly = true)
public class QuizReportService {
    private static final Logger log = LoggerFactory.getLogger(QuizReportService.class);
    static final double LOW_SUCCESS_RATE = 40.0;
    static final int MIN_ATTEMPTS_FOR_ALERT = 3;

    private final QuizRepository quizRepository;
    private final AttemptRepository attemptRepository;
    private final ScoreDisputeRepository disputeRepository;
    private final CoursClient coursClient;
    private final ReclamationClient reclamationClient;
    private final ForumClient forumClient;

    public QuizReportService(QuizRepository quizRepository, AttemptRepository attemptRepository,
                             ScoreDisputeRepository disputeRepository, CoursClient coursClient,
                             ReclamationClient reclamationClient, ForumClient forumClient) {
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
        this.disputeRepository = disputeRepository;
        this.coursClient = coursClient;
        this.reclamationClient = reclamationClient;
        this.forumClient = forumClient;
    }

    public QuizReportResponse report(Long quizId) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz " + quizId + " introuvable"));
        Map<String, String> sources = new LinkedHashMap<>();
        List<String> alerts = new ArrayList<>();

        // 1) MS1 (obligatoire)
        CourseDto course;
        try {
            course = coursClient.findById(quiz.getCourseId());
        } catch (FeignException.NotFound exception) {
            throw new ResourceNotFoundException("Cours " + quiz.getCourseId() + " introuvable dans MS1");
        }
        sources.put("ms1-courses", "UP");
        if (course.isArchived() && !quiz.isClosed()) {
            alerts.add("Le cours est archive mais le quiz est encore ouvert");
        }

        // 2) statistiques locales
        AttemptStats stats = stats(quiz, attemptRepository.findByQuizId(quizId));
        if (stats.count() >= MIN_ATTEMPTS_FOR_ALERT && stats.successRatePercent() < LOW_SUCCESS_RATE) {
            alerts.add("Taux de reussite de " + stats.successRatePercent() + " % : quiz probablement trop difficile");
        }
        if (stats.openDisputes() > 0) {
            alerts.add(stats.openDisputes() + " contestation(s) de note en attente sur ce quiz");
        }

        // 3) MS3 (facultatif) : reclamations en attente sur le cours
        ClaimsInfo claims = null;
        try {
            List<ClaimDto> pending = reclamationClient.findAll().stream()
                    .filter(claim -> Objects.equals(claim.courseId(), quiz.getCourseId()))
                    .filter(ClaimDto::isPending)
                    .toList();
            claims = new ClaimsInfo(pending.size(), pending.stream().map(ClaimDto::subject).toList());
            sources.put("ms3-reclamations", "UP");
            if (!pending.isEmpty()) {
                alerts.add(pending.size() + " reclamation(s) en attente sur ce cours");
            }
        } catch (FeignException exception) {
            sources.put("ms3-reclamations", "UNAVAILABLE");
            log.warn("Rapport du quiz {} : MS3 indisponible ({})", quizId, exception.status());
        }

        // 4) MS4 (facultatif) : questions du forum sur le cours
        ForumInfo forum = null;
        try {
            List<ForumQuestionDto> questions = forumClient.findByCourse(quiz.getCourseId());
            int unsolved = (int) questions.stream().filter(question -> !question.solved()).count();
            forum = new ForumInfo(questions.size(), unsolved);
            sources.put("ms4-forum", "UP");
            if (unsolved > 0) {
                alerts.add(unsolved + " question(s) sans reponse acceptee sur le forum de ce cours");
            }
        } catch (FeignException exception) {
            sources.put("ms4-forum", "UNAVAILABLE");
            log.warn("Rapport du quiz {} : MS4 indisponible ({})", quizId, exception.status());
        }

        return new QuizReportResponse(quiz.getId(), quiz.getTitle(),
                quiz.isClosed() ? "CLOSED" : "OPEN",
                new CourseInfo(course.id(), course.title(), course.status(), course.teacherId()),
                stats, claims, forum, sources, alerts);
    }

    private AttemptStats stats(Quiz quiz, List<Attempt> attempts) {
        int maxScore = QuizService.maxScore(quiz);
        int count = attempts.size();
        double average = attempts.stream().mapToInt(Attempt::getScore).average().orElse(0);
        int best = attempts.stream().mapToInt(Attempt::getScore).max().orElse(0);
        long passed = attempts.stream().filter(a -> QuizService.isPassed(a.getScore(), maxScore)).count();
        double successRate = count == 0 ? 0 : round(100.0 * passed / count);
        long openDisputes = disputeRepository.countByQuizIdAndStatus(quiz.getId(), DisputeStatus.OPEN);
        return new AttemptStats(count, maxScore, round(average), best, successRate, openDisputes);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
