package tn.esprit.unilearn.reclamation.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.unilearn.reclamation.client.ForumClient;
import tn.esprit.unilearn.reclamation.client.QuizClient;
import tn.esprit.unilearn.reclamation.dto.remote.StudentResultDto;
import tn.esprit.unilearn.reclamation.dto.remote.CourseDto;
import tn.esprit.unilearn.reclamation.dto.remote.ForumQuestionDto;
import tn.esprit.unilearn.reclamation.dto.remote.QuizDto;
import tn.esprit.unilearn.reclamation.entity.Claim;
import tn.esprit.unilearn.reclamation.entity.ClaimStatus;
import tn.esprit.unilearn.reclamation.repository.ClaimRepository;

import java.util.*;

/**
 * FONCTIONNALITE SYNCHRONE n.4 (3 microservices : MS1 Cours + MS2 Quiz + MS4 Forum)
 * Dossier d'un etudiant pour un cours, destine a l'enseignant qui traite ses reclamations :
 * notes de quiz (MS2), activite au forum (MS4), reclamations (MS3) et indicateurs calcules
 * (moyenne, taux de reussite, risque de decrochage, reclamations repetees).
 * Chaque service distant peut etre indisponible : la section correspondante est marquee
 * "disponible": false au lieu de faire echouer tout le dossier (tolerance aux pannes).
 */
@Service
@Transactional(readOnly = true)
public class StudentDossierService {

    private static final Logger log = LoggerFactory.getLogger(StudentDossierService.class);

    private final ClaimService claimService;
    private final QuizClient quizClient;
    private final ForumClient forumClient;
    private final ClaimRepository repo;

    public StudentDossierService(ClaimService claimService, QuizClient quizClient,
                                 ForumClient forumClient, ClaimRepository repo) {
        this.claimService = claimService;
        this.quizClient = quizClient;
        this.forumClient = forumClient;
        this.repo = repo;
    }

    public Map<String, Object> dossier(String studentId, Long courseId) {
        // MS1 est obligatoire : sans cours, pas de dossier (404 si inconnu, 503 si MS1 en panne)
        CourseDto course = claimService.getCourse(courseId);

        Map<String, Object> quizzes = quizSection(studentId, courseId);
        Map<String, Object> forum = forumSection(studentId, courseId);
        Map<String, Object> claims = claimSection(studentId, courseId);

        Map<String, Object> d = new LinkedHashMap<>();
        d.put("studentId", studentId);
        d.put("course", Map.of("id", course.id(), "title", course.title(), "teacherId", course.teacherId()));
        d.put("quizzes", quizzes);
        d.put("forum", forum);
        d.put("claims", claims);
        d.put("alerts", alerts(quizzes, forum, claims));
        return d;
    }

    /** MS2 : tous les quiz du cours, et la note de l'etudiant a chacun. */
    private Map<String, Object> quizSection(String studentId, Long courseId) {
        Map<String, Object> s = new LinkedHashMap<>();
        try {
            List<Map<String, Object>> rows = new ArrayList<>();
            int taken = 0, passed = 0;
            double sumPercent = 0;
            List<QuizDto> quizzes = quizClient.findByCourse(courseId);
            // un seul appel a MS2 pour toutes les tentatives de l'etudiant
            List<StudentResultDto> attemptsOfStudent = quizClient.resultsOfStudent(studentId);
            for (QuizDto q : quizzes) {
                Optional<StudentResultDto> a = attemptsOfStudent.stream()
                        .filter(x -> q.id().equals(x.quizId()))
                        .max(Comparator.comparing(StudentResultDto::date));
                int max = q.maxScore();
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("quizId", q.id());
                row.put("title", q.title());
                row.put("maxScore", max);
                if (a.isPresent()) {
                    taken++;
                    double percent = max == 0 ? 0 : 100.0 * a.get().score() / max;
                    sumPercent += percent;
                    if (percent >= 50) passed++;
                    row.put("score", a.get().score());
                    row.put("percent", Math.round(percent));
                } else {
                    row.put("score", null);
                }
                rows.add(row);
            }
            s.put("disponible", true);
            s.put("total", quizzes.size());
            s.put("taken", taken);
            s.put("passed", passed);
            s.put("averagePercent", taken == 0 ? null : Math.round(sumPercent / taken));
            s.put("details", rows);
        } catch (FeignException e) {
            log.warn("Dossier : MS2 Quiz indisponible ({})", e.getMessage());
            s.put("disponible", false);
            s.put("message", "MS2 Quiz indisponible");
        }
        return s;
    }

    /** MS4 : questions posees par l'etudiant sur le forum de ce cours. */
    private Map<String, Object> forumSection(String studentId, Long courseId) {
        Map<String, Object> s = new LinkedHashMap<>();
        try {
            List<ForumQuestionDto> all = forumClient.findByCourse(courseId);
            List<ForumQuestionDto> mine = all.stream().filter(q -> studentId.equals(q.authorId())).toList();
            long answersGiven = all.stream()
                    .flatMap(q -> q.answers() == null ? java.util.stream.Stream.empty() : q.answers().stream())
                    .filter(a -> studentId.equals(a.authorId())).count();
            s.put("disponible", true);
            s.put("questionsAsked", mine.size());
            s.put("questionsSolved", mine.stream().filter(ForumQuestionDto::solved).count());
            s.put("answersGiven", answersGiven);
            s.put("questions", mine.stream().map(q -> Map.of("id", q.id(), "title", q.title(), "solved", q.solved())).toList());
        } catch (FeignException e) {
            log.warn("Dossier : MS4 Forum indisponible ({})", e.getMessage());
            s.put("disponible", false);
            s.put("message", "MS4 Forum indisponible");
        }
        return s;
    }

    /** MS3 (local) : reclamations de l'etudiant sur ce cours. */
    private Map<String, Object> claimSection(String studentId, Long courseId) {
        List<Claim> claims = repo.findByStudentIdAndCourseId(studentId, courseId);
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("total", claims.size());
        s.put("open", claims.stream().filter(c -> c.getStatus() == ClaimStatus.OPEN || c.getStatus() == ClaimStatus.IN_PROGRESS).count());
        s.put("rejected", claims.stream().filter(c -> c.getStatus() == ClaimStatus.REJECTED).count());
        s.put("list", claims.stream().map(c -> Map.of("id", c.getId(), "type", c.getType(), "status", c.getStatus(),
                "subject", c.getSubject())).toList());
        return s;
    }

    /** Indicateurs calcules a partir des 3 sources. */
    private List<String> alerts(Map<String, Object> quizzes, Map<String, Object> forum, Map<String, Object> claims) {
        List<String> alerts = new ArrayList<>();
        if (Boolean.TRUE.equals(quizzes.get("disponible"))) {
            Object avg = quizzes.get("averagePercent");
            if (avg instanceof Long a && a < 50) {
                alerts.add("Moyenne aux quiz sous 50 % (" + a + " %) : etudiant en difficulte");
            }
            if ((int) quizzes.get("total") > 0 && (int) quizzes.get("taken") == 0) {
                alerts.add("Aucun quiz passe dans ce cours");
            }
        }
        if (Boolean.TRUE.equals(forum.get("disponible")) && ((Number) forum.get("questionsAsked")).intValue() == 0
                && quizzes.get("averagePercent") instanceof Long a && a < 50) {
            alerts.add("Risque de decrochage : en difficulte mais ne pose aucune question au forum");
        }
        if (((Number) claims.get("rejected")).longValue() >= 2) {
            alerts.add("Plusieurs reclamations deja rejetees : verifier le bien-fonde avant de traiter");
        }
        return alerts;
    }
}
