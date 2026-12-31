package com.unilearn.ms1.courses.messaging;

import java.time.Instant;

/** Message sent as JSON. MS2 reads courseId and occurredAt. */
public record CourseEvent(Long courseId, String title, String teacherId, Instant occurredAt) {
}
