package com.unilearn.notification.entity;

/** Canal par lequel la notification est arrivee. */
public enum NotificationChannel {
    /** Appel REST synchrone depuis MS4 (OpenFeign). */
    FEIGN,
    /** Message asynchrone consomme depuis la queue forumQueue (RabbitMQ). */
    RABBITMQ
}
