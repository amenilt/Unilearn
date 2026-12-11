package com.unilearn.quiz.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

/** Evenement attendu de MS3 (cle claim.resolved) : status final RESOLVED ou REJECTED. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ClaimResolvedEvent(Long claimId, String status, String response, Instant occurredAt) {
}
