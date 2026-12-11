package com.unilearn.notification.entity;

/** Evenements du forum qui produisent une notification. */
public enum NotificationType {
    /** Nouvelle question publiee (message asynchrone RabbitMQ). */
    NEW_QUESTION,
    /** Nouvelle reponse a une question (appel synchrone OpenFeign). */
    NEW_ANSWER
}
