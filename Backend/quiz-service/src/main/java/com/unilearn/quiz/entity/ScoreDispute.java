package com.unilearn.quiz.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Contestation d'une note de quiz.
 * Elle est suivie comme une reclamation dans MS3 (claimId) : MS2 garde seulement le lien
 * et les informations necessaires pour appliquer la decision quand MS3 publie claim.resolved.
 */
@Entity
@Table(name = "score_disputes")
@Getter
@Setter
@NoArgsConstructor
public class ScoreDispute {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Une seule contestation par tentative. */
    @Column(nullable = false, unique = true)
    private Long attemptId;

    @Column(nullable = false)
    private Long quizId;

    @Column(nullable = false)
    private Long courseId;

    @Column(nullable = false)
    private String studentId;

    private int scoreAtDispute;

    private int maxScore;

    @Column(length = 1000)
    private String reason;

    /** Identifiant de la reclamation creee dans MS3. */
    @Column(unique = true)
    private Long claimId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DisputeStatus status = DisputeStatus.OPEN;

    private LocalDateTime createdAt;

    private LocalDateTime resolvedAt;
}
