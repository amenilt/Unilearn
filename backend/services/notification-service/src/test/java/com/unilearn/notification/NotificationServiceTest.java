package com.unilearn.notification;

import com.unilearn.notification.consumer.ForumEventConsumer;
import com.unilearn.notification.dto.NotificationDtos.NotificationRequest;
import com.unilearn.notification.entity.Notification;
import com.unilearn.notification.entity.NotificationChannel;
import com.unilearn.notification.entity.NotificationType;
import com.unilearn.notification.exception.ResourceNotFoundException;
import com.unilearn.notification.repository.NotificationRepository;
import com.unilearn.notification.security.SecurityConfig;
import com.unilearn.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NotificationServiceTest {

    private NotificationRepository repository;
    private NotificationService service;
    private JwtDecoder jwtDecoder;
    private ForumEventConsumer consumer;

    @BeforeEach
    void setUp() {
        repository = mock(NotificationRepository.class);
        when(repository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new NotificationService(repository);
        jwtDecoder = mock(JwtDecoder.class);
        consumer = new ForumEventConsumer(service, jwtDecoder, new SecurityConfig().jwtAuthenticationConverter());
    }

    @Test
    void feignNotificationIsPersonal() {
        Notification n = service.create(new NotificationRequest("student1", NotificationType.NEW_ANSWER,
                "Nouvelle reponse", "q1"), "teacher1");

        assertThat(n.getRecipientId()).isEqualTo("student1");
        assertThat(n.getChannel()).isEqualTo(NotificationChannel.FEIGN);
        assertThat(n.getTriggeredBy()).isEqualTo("teacher1");
        assertThat(n.isRead()).isFalse();
    }

    @Test
    void rabbitMessageWithValidTokenIsSavedAsBroadcast() {
        when(jwtDecoder.decode("abc")).thenReturn(jwt("student1", "student"));

        consumer.recevoirNotification("Nouvelle question sur le forum : Test", "Bearer abc");

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getRecipientId()).isEqualTo(Notification.ALL_USERS);
        assertThat(captor.getValue().getChannel()).isEqualTo(NotificationChannel.RABBITMQ);
        assertThat(captor.getValue().getType()).isEqualTo(NotificationType.NEW_QUESTION);
        assertThat(captor.getValue().getTriggeredBy()).isEqualTo("student1");
    }

    @Test
    void rabbitMessageWithoutTokenIsRejected() {
        assertThatThrownBy(() -> consumer.recevoirNotification("x", (String) null))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void rabbitMessageWithInvalidTokenIsRejected() {
        when(jwtDecoder.decode("bad")).thenThrow(new BadJwtException("expired"));

        assertThatThrownBy(() -> consumer.recevoirNotification("x", "Bearer bad"))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void keycloakRealmRolesBecomeSpringRoles() {
        var auth = new SecurityConfig().jwtAuthenticationConverter().convert(jwt("admin1", "admin", "teacher"));

        assertThat(auth.getName()).isEqualTo("admin1");
        assertThat(auth.getAuthorities()).extracting(Object::toString)
                .containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_TEACHER");
    }

    @Test
    void unknownNotificationGives404() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    private static Jwt jwt(String username, String... roles) {
        return Jwt.withTokenValue("t").header("alg", "RS256")
                .claim("preferred_username", username)
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .issuer("http://localhost:8180/realms/unilearn")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300))
                .build();
    }
}
