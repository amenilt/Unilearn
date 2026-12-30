package com.unilearn.ms4.forum.client;

import java.time.Instant;

/** DTO distants : memes champs (cles JSON) que ceux de notification-service. */
public final class NotificationDtos {

    private NotificationDtos() {
    }

    /** Types reconnus par notification-service. */
    public static final String NEW_ANSWER = "NEW_ANSWER";

    public record NotificationRequest(String recipientId, String type, String message, String questionId) {
    }

    public record NotificationResponse(Long id, String recipientId, String type, String channel,
                                       String message, String questionId, boolean read,
                                       String triggeredBy, Instant createdAt) {
    }
}
