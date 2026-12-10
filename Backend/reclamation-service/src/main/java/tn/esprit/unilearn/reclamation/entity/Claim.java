package tn.esprit.unilearn.reclamation.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Reclamation deposee par un etudiant.
 * studentId, courseId et referenceId sont de SIMPLES IDENTIFIANTS (pas de @ManyToOne) :
 * les donnees vivent dans les autres microservices (MS1, MS2, MS4, MS5).
 *
 * Unicite (student_id, type, reference_id) : un etudiant ne peut pas deposer deux fois
 * la meme reclamation (meme cours, meme tentative de quiz, meme message du forum, meme duel).
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_claim_student_type_ref",
        columnNames = {"student_id", "type", "reference_id"}))
@Getter
@Setter
@NoArgsConstructor
public class Claim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ClaimType type = ClaimType.COURSE;

    /** Etudiant qui depose (ou qui signale, pour FORUM_REPORT). */
    @Column(name = "student_id", nullable = false)
    private String studentId;

    @Column(name = "course_id")
    private Long courseId;

    /** Objet concerne : COURSE-1, QUIZ-3-ATTEMPT-7, FORUM-<idQuestion>, DUEL-4... */
    @Column(name = "reference_id", nullable = false)
    private String referenceId;

    @Column(nullable = false)
    private String subject;

    @Column(length = 2000, nullable = false)
    private String description;

    /** Date du probleme signale (facultative : date du jour par defaut). */
    private LocalDate incidentDate;

    @Enumerated(EnumType.STRING)
    private ClaimStatus status = ClaimStatus.OPEN;

    @Enumerated(EnumType.STRING)
    private ClaimPriority priority = ClaimPriority.NORMAL;

    /** Responsable du traitement : enseignant du cours (MS1), "moderation", "admin-duels"... */
    private String assignedTo;

    /** Note contestee (QUIZ_GRADE) : copie prise dans MS2 au moment du depot. */
    private Integer contestedScore;
    private Integer maxScore;

    /** Personne visee par un signalement (auteur du message du forum, adversaire du duel). */
    private String targetUserId;

    /** Solution proposee automatiquement (question resolue du forum MS4). */
    @Column(length = 500)
    private String suggestion;

    /** Escalade automatique (asynchrone) : reclamation restee OPEN trop longtemps. */
    private boolean escalated;
    private LocalDateTime escalatedAt;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // Association 1..N : une reclamation possede plusieurs commentaires
    @OneToMany(mappedBy = "claim", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("date ASC")
    private List<ClaimComment> comments = new ArrayList<>();

    public void addComment(ClaimComment comment) {
        comment.setClaim(this);
        comments.add(comment);
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
        if (incidentDate == null) {
            incidentDate = LocalDate.now();
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
