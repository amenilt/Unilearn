package com.unilearn.ms1.courses.messaging;

/** RabbitMQ contract of the UniLearn team: one topic exchange, one routing key per event. */
public final class MessagingNames {

    public static final String EXCHANGE = "unilearn.events";
    public static final String COURSE_PUBLISHED = "course.published";
    public static final String COURSE_ARCHIVED = "course.archived"; // MS2 closes the quizzes of the course

    private MessagingNames() {
    }
}
