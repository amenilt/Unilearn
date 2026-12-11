package com.unilearn.notification.repository;

import com.unilearn.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByRecipientIdInOrderByCreatedAtDesc(Collection<String> recipientIds);

    List<Notification> findAllByOrderByCreatedAtDesc();
}
