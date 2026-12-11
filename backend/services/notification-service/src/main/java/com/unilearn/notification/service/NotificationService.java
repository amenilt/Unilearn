package com.unilearn.notification.service;

import com.unilearn.notification.dto.NotificationDtos.NotificationRequest;
import com.unilearn.notification.entity.Notification;
import com.unilearn.notification.entity.NotificationChannel;
import com.unilearn.notification.entity.NotificationType;
import com.unilearn.notification.exception.ResourceNotFoundException;
import com.unilearn.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class NotificationService {

    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    /** Notification recue en synchrone depuis MS4 (OpenFeign). */
    public Notification create(NotificationRequest req) {
        return repository.save(new Notification(req.recipientId(), req.type(), NotificationChannel.FEIGN,
                req.message(), req.questionId()));
    }

    /** Notification recue en asynchrone depuis la queue forumQueue (RabbitMQ). */
    public Notification saveBroadcast(String message) {
        return repository.save(new Notification(Notification.ALL_USERS, NotificationType.NEW_QUESTION,
                NotificationChannel.RABBITMQ, message, null));
    }

    @Transactional(readOnly = true)
    public List<Notification> findAll() {
        return repository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public Notification findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification introuvable : " + id));
    }

    /** Notifications personnelles de l'utilisateur + notifications diffusees a tous. */
    @Transactional(readOnly = true)
    public List<Notification> findForUser(String userId) {
        return repository.findByRecipientIdInOrderByCreatedAtDesc(List.of(userId, Notification.ALL_USERS));
    }

    public Notification markAsRead(Long id) {
        Notification n = findById(id);
        n.setRead(true);
        return n;
    }

    public void delete(Long id) {
        repository.delete(findById(id));
    }
}
