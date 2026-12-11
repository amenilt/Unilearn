package com.unilearn.notification;

import com.unilearn.notification.consumer.ForumEventConsumer;
import com.unilearn.notification.dto.NotificationDtos.NotificationRequest;
import com.unilearn.notification.entity.Notification;
import com.unilearn.notification.entity.NotificationChannel;
import com.unilearn.notification.entity.NotificationType;
import com.unilearn.notification.exception.ResourceNotFoundException;
import com.unilearn.notification.repository.NotificationRepository;
import com.unilearn.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NotificationServiceTest {

    private NotificationRepository repository;
    private NotificationService service;

    @BeforeEach
    void setUp() {
        repository = mock(NotificationRepository.class);
        when(repository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new NotificationService(repository);
    }

    @Test
    void feignNotificationIsPersonal() {
        Notification n = service.create(new NotificationRequest("student-1", NotificationType.NEW_ANSWER,
                "Nouvelle reponse", "q1"));

        assertThat(n.getRecipientId()).isEqualTo("student-1");
        assertThat(n.getChannel()).isEqualTo(NotificationChannel.FEIGN);
        assertThat(n.isRead()).isFalse();
    }

    @Test
    void rabbitMessageIsSavedAsBroadcast() {
        new ForumEventConsumer(service).recevoirNotification("Nouvelle question sur le forum : Test");

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getRecipientId()).isEqualTo(Notification.ALL_USERS);
        assertThat(captor.getValue().getChannel()).isEqualTo(NotificationChannel.RABBITMQ);
        assertThat(captor.getValue().getType()).isEqualTo(NotificationType.NEW_QUESTION);
    }

    @Test
    void unknownNotificationGives404() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(99L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
