package tn.esprit.unilearn.reclamation.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.unilearn.reclamation.client.CourseClient;
import tn.esprit.unilearn.reclamation.client.ForumClient;
import tn.esprit.unilearn.reclamation.client.StudentClient;
import tn.esprit.unilearn.reclamation.dto.ClaimDetails;
import tn.esprit.unilearn.reclamation.dto.ClaimRequest;
import tn.esprit.unilearn.reclamation.dto.ClaimUpdateRequest;
import tn.esprit.unilearn.reclamation.dto.CommentRequest;
import tn.esprit.unilearn.reclamation.dto.remote.CourseDto;
import tn.esprit.unilearn.reclamation.dto.remote.ForumQuestionDto;
import tn.esprit.unilearn.reclamation.dto.remote.StudentDto;
import tn.esprit.unilearn.reclamation.entity.*;
import tn.esprit.unilearn.reclamation.exception.ApiException;
import tn.esprit.unilearn.reclamation.messaging.ClaimEvents;
import tn.esprit.unilearn.reclamation.repository.ClaimCommentRepository;
import tn.esprit.unilearn.reclamation.repository.ClaimRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional
public class ClaimService {

    private static final Logger log = LoggerFactory.getLogger(ClaimService.class);

    private final ClaimRepository repo;
    private final ClaimCommentRepository commentRepo;
    private final StudentClient studentClient;
    private final CourseClient courseClient;
    private final ForumClient forumClient;
    private final ApplicationEventPublisher events;

    public ClaimService(ClaimRepository repo, ClaimCommentRepository commentRepo, StudentClient studentClient,
                        CourseClient courseClient, ForumClient forumClient, ApplicationEventPublisher events) {
        this.repo = repo;
        this.commentRepo = commentRepo;
        this.studentClient = studentClient;
        this.courseClient = courseClient;
        this.forumClient = forumClient;
        this.events = events;
    }

    /** Liste avec filtres optionnels. */
    @Transactional(readOnly = true)
    public List<Claim> findAll(ClaimStatus status, String studentId, Long courseId, ClaimType type, ClaimPriority priority) {
        return repo.findAll().stream()
                .filter(c -> status == null || c.getStatus() == status)
                .filter(c -> studentId == null || c.getStudentId().equals(studentId))
                .filter(c -> courseId == null || courseId.equals(c.getCourseId()))
                .filter(c -> type == null || c.getType() == type)
                .filter(c -> priority == null || c.getPriority() == priority)
                .toList();
    }

    @Transactional(readOnly = true)
    public Claim findById(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Reclamation " + id + " introuvable"));
    }

    /** GET /{id} : la reclamation enrichie avec l'etudiant et le cours (2 appels Feign). */
    @Transactional(readOnly = true)
    public ClaimDetails findDetails(Long id) {
        Claim claim = findById(id);
        CourseDto course = claim.getCourseId() == null ? null : getCourse(claim.getCourseId());
        return new ClaimDetails(claim, getStudent(claim.getStudentId()), course);
    }

    /**
     * FONCTIONNALITE SYNCHRONE n.3 (>= 2 microservices : MS-ETUDIANTS + MS1-COURS + MS4-FORUM)
     * Reclamation sur un cours, avec affectation automatique a l'enseignant et suggestion du forum.
     */
    public Claim create(ClaimRequest req) {
        // Regle 1 : l'etudiant doit exister (Feign -> MS-ETUDIANTS), sinon 404
        getStudent(req.studentId());

        // Regle 2 : le cours doit exister (Feign -> MS1-COURS), sinon 404
        CourseDto course = getCourse(req.courseId());

        // Regle 3 : le cours doit etre disponible, sinon 409
        if (!course.available()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Le cours " + course.id() + " (" + course.title() + ") est ferme : reclamation impossible");
        }

        // Regle 4 : une seule reclamation par etudiant et par cours, sinon 409
        String reference = "COURSE-" + req.courseId();
        if (repo.existsByStudentIdAndTypeAndReferenceId(req.studentId(), ClaimType.COURSE, reference)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "L'etudiant " + req.studentId() + " a deja une reclamation sur le cours " + req.courseId());
        }

        // Regle 5 : la date du probleme ne peut pas etre dans le futur, sinon 400
        checkDate(req.incidentDate());

        Claim claim = new Claim();
        claim.setType(ClaimType.COURSE);
        claim.setStudentId(req.studentId());
        claim.setCourseId(req.courseId());
        claim.setReferenceId(reference);
        claim.setSubject(req.subject());
        claim.setDescription(req.description());
        claim.setIncidentDate(req.incidentDate()); // null => date du jour (@PrePersist)

        // Regle 6 : affectation automatique a l'enseignant responsable du cours (donnee de MS1)
        claim.setAssignedTo(course.teacherId());

        // Regle 7 : un probleme ancien (> 30 jours) est moins prioritaire qu'un probleme recent
        boolean old = req.incidentDate() != null && req.incidentDate().isBefore(LocalDate.now().minusDays(30));
        claim.setPriority(old ? ClaimPriority.LOW : ClaimPriority.NORMAL);

        // Regle 8 : chercher au forum (MS4) une question DEJA RESOLUE sur le meme sujet
        claim.setSuggestion(findForumSuggestion(course.id(), req.subject() + " " + req.description()));

        Claim saved = repo.save(claim);
        log.info("Reclamation {} deposee par {} sur le cours {} -> affectee a {} (suggestion forum : {})",
                saved.getId(), saved.getStudentId(), saved.getCourseId(), saved.getAssignedTo(),
                saved.getSuggestion() != null);
        return saved;
    }

    /**
     * Cherche une question resolue du forum du cours qui partage des mots-cles avec la reclamation.
     * MS4 est OPTIONNEL ici : s'il est en panne, on depose quand meme la reclamation sans suggestion.
     */
    private String findForumSuggestion(Long courseId, String text) {
        Set<String> keywords = keywords(text);
        try {
            return forumClient.findByCourse(courseId).stream()
                    .filter(ForumQuestionDto::solved)
                    .map(q -> Map.entry(q, score(q, keywords)))
                    .filter(e -> e.getValue() > 0)
                    .max(Comparator.comparingInt(Map.Entry::getValue))
                    .map(e -> "Question deja resolue au forum : \"" + e.getKey().title() + "\" (id " + e.getKey().id() + ")")
                    .orElse(null);
        } catch (FeignException e) {
            log.warn("MS4-FORUM indisponible, pas de suggestion : {}", e.getMessage());
            return null;
        }
    }

    private static Set<String> keywords(String text) {
        Set<String> words = new HashSet<>();
        for (String w : text.toLowerCase(Locale.ROOT).split("[^\\p{L}0-9]+")) {
            if (w.length() >= 4) words.add(w);
        }
        return words;
    }

    private static int score(ForumQuestionDto q, Set<String> keywords) {
        Set<String> qWords = keywords(q.title() + " " + q.body() + " " + String.join(" ",
                q.tags() == null ? List.of() : q.tags()));
        qWords.retainAll(keywords);
        return qWords.size();
    }

    /** PUT : modifier le sujet, la description ou la date (seulement si OPEN). */
    public Claim update(Long id, ClaimUpdateRequest req) {
        Claim claim = findById(id);
        if (claim.getStatus() != ClaimStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "Seule une reclamation OPEN peut etre modifiee");
        }
        if (req.subject() != null && !req.subject().isBlank()) claim.setSubject(req.subject());
        if (req.description() != null && !req.description().isBlank()) claim.setDescription(req.description());
        if (req.incidentDate() != null) {
            checkDate(req.incidentDate());
            claim.setIncidentDate(req.incidentDate());
        }
        return repo.save(claim);
    }

    public void delete(Long id) {
        repo.delete(findById(id));
    }

    /**
     * FONCTIONNALITE ASYNCHRONE n.1 (MS3 -> RabbitMQ -> MS5)
     * Changement de statut : 409 si la transition est interdite ; sinon on publie claim.status.changed.
     * MS5 notifie l'etudiant, lui donne un badge et annule le duel si un litige est confirme.
     */
    public Claim changeStatus(Long id, ClaimStatus target) {
        Claim claim = findById(id);
        ClaimStatus old = claim.getStatus();
        if (!old.canMoveTo(target)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Transition interdite : " + old + " -> " + target + " (autorisees : " + old.nextAllowed() + ")");
        }
        claim.setStatus(target);
        Claim saved = repo.save(claim);
        log.info("Reclamation {} : {} -> {}", id, old, target);
        events.publishEvent(new ClaimEvents.ClaimStatusChanged(saved.getId(), saved.getType().name(),
                saved.getStudentId(), saved.getTargetUserId(), saved.getReferenceId(), saved.getCourseId(),
                old.name(), target.name(), LocalDateTime.now()));
        return saved;
    }

    public ClaimComment addComment(Long id, CommentRequest req) {
        Claim claim = findById(id);
        ClaimComment comment = new ClaimComment(req.authorId(), req.text());
        claim.addComment(comment);
        return commentRepo.save(comment);
    }

    /**
     * Score de fair-play d'un joueur, appele en SYNCHRONE par MS5 avant de creer un duel.
     * Litiges CONFIRMES (RESOLVED) contre lui : -30 points chacun ; litiges en cours : -10.
     * A partir de 2 litiges confirmes, le joueur ne peut plus lancer de duel.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> fairPlay(String userId) {
        List<Claim> against = repo.findByTypeAndTargetUserId(ClaimType.DUEL_DISPUTE, userId);
        long confirmed = against.stream().filter(c -> c.getStatus() == ClaimStatus.RESOLVED).count();
        long pending = against.stream()
                .filter(c -> c.getStatus() == ClaimStatus.OPEN || c.getStatus() == ClaimStatus.IN_PROGRESS).count();
        int score = (int) Math.max(0, 100 - 30 * confirmed - 10 * pending);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", userId);
        m.put("disputesAgainst", against.size());
        m.put("confirmedDisputes", confirmed);
        m.put("pendingDisputes", pending);
        m.put("fairPlayScore", score);
        m.put("allowedToDuel", confirmed < 2);
        return m;
    }

    // ---------- appels distants communs ----------

    public StudentDto getStudent(String studentId) {
        try {
            return studentClient.findById(studentId);
        } catch (FeignException.NotFound e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Etudiant " + studentId + " introuvable dans MS-ETUDIANTS");
        }
    }

    public CourseDto getCourse(Long courseId) {
        try {
            return courseClient.findById(courseId);
        } catch (FeignException.NotFound e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Cours " + courseId + " introuvable dans MS1-COURS");
        }
    }

    static void checkDate(LocalDate date) {
        if (date != null && date.isAfter(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "incidentDate (" + date + ") ne peut pas etre dans le futur");
        }
    }
}
