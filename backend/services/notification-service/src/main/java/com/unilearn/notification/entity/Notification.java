package com.unilearn.notification.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "notifications")
public class Notification {

    /** Destinataire "all" = notification diffusee a tous les etudiants. */
    public static final String ALL_USERS = "all";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String recipientId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NotificationChannel channel;

    @Column(nullable = false, length = 500)
    private String message;

    /** Identifiant de la question concernee dans MS4 (optionnel). */
    private String questionId;

    private boolean read;

    /** Utilisateur Keycloak a l'origine de la notification (preferred_username du jeton). */
    private String triggeredBy;

    @Column(nullable = false)
    private Instant createdAt;

    public Notification() {
    }

    public Notification(String recipientId, NotificationType type, NotificationChannel channel,
                        String message, String questionId) {
        this.recipientId = recipientId;
        this.type = type;
        this.channel = channel;
        this.message = message;
        this.questionId = questionId;
        this.read = false;
        this.createdAt = Instant.now();
    }

    public String getTriggeredBy() { return triggeredBy; }
    public void setTriggeredBy(String triggeredBy) { this.triggeredBy = triggeredBy; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getRecipientId() { return recipientId; }
    public void setRecipientId(String recipientId) { this.recipientId = recipientId; }

    public NotificationType getType() { return type; }
    public void setType(NotificationType type) { this.type = type; }

    public NotificationChannel getChannel() { return channel; }
    public void setChannel(NotificationChannel channel) { this.channel = channel; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getQuestionId() { return questionId; }
    public void setQuestionId(String questionId) { this.questionId = questionId; }

    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
