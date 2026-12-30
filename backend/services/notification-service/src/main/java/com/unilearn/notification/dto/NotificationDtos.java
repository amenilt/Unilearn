package com.unilearn.notification.dto;

import com.unilearn.notification.entity.Notification;
import com.unilearn.notification.entity.NotificationChannel;
import com.unilearn.notification.entity.NotificationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    /** Corps recu de MS4 (OpenFeign) pour creer une notification. */
    public record NotificationRequest(
            @NotBlank String recipientId,
            @NotNull NotificationType type,
            @NotBlank @Size(max = 500) String message,
            String questionId) {
    }

    public record NotificationResponse(
            Long id,
            String recipientId,
            NotificationType type,
            NotificationChannel channel,
            String message,
            String questionId,
            boolean read,
            String triggeredBy,
            Instant createdAt) {

        public static NotificationResponse of(Notification n) {
            return new NotificationResponse(n.getId(), n.getRecipientId(), n.getType(), n.getChannel(),
                    n.getMessage(), n.getQuestionId(), n.isRead(), n.getTriggeredBy(), n.getCreatedAt());
        }
    }
}
