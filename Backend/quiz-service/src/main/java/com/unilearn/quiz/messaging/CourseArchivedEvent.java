package com.unilearn.quiz.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

/** Evenement attendu de MS1 (cle course.archived) : le cours n'accepte plus d'activite. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CourseArchivedEvent(Long courseId, Instant occurredAt) {
}
