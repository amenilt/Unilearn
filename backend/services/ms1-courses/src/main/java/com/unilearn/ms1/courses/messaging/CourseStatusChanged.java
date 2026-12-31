package com.unilearn.ms1.courses.messaging;

import com.unilearn.ms1.courses.domain.CourseStatus;

/** Internal Spring event: CourseService does not know that RabbitMQ exists. */
public record CourseStatusChanged(CourseStatus status, CourseEvent event) {
}
