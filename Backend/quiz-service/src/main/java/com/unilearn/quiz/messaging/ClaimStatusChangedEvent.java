package com.unilearn.quiz.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Evenement publie par MS3 (cle claim.status.changed) a chaque changement de statut d'une reclamation.
 * MS2 ne lit que les champs utiles ; les autres (type, studentId, courseId, oldStatus, at...) sont ignores.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ClaimStatusChangedEvent(Long claimId, String oldStatus, String newStatus) {
}
