package com.unilearn.notification.controller;

import com.unilearn.notification.dto.NotificationDtos.NotificationRequest;
import com.unilearn.notification.dto.NotificationDtos.NotificationResponse;
import com.unilearn.notification.entity.Notification;
import com.unilearn.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Notifications du forum (OpenFeign + RabbitMQ)")
public class NotificationController {

    private static final Logger log = LoggerFactory.getLogger(NotificationController.class);

    private final NotificationService service;

    @Value("${server.port}")
    private String port;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @Operation(summary = "Creer une notification (appele par MS4 via OpenFeign)")
    @ApiResponse(responseCode = "201", description = "Notification creee")
    @ApiResponse(responseCode = "400", description = "Donnees invalides")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NotificationResponse create(@Valid @RequestBody NotificationRequest req, Authentication auth) {
        log.info("[NOTIFICATION:{}] POST /api/notifications -> {} pour {} (jeton de {})",
                port, req.type(), req.recipientId(), auth.getName());
        return NotificationResponse.of(service.create(req, auth.getName()));
    }

    @Operation(summary = "Lister toutes les notifications")
    @GetMapping
    public List<NotificationResponse> findAll() {
        return service.findAll().stream().map(NotificationResponse::of).toList();
    }

    @Operation(summary = "Recuperer une notification par ID")
    @ApiResponse(responseCode = "404", description = "Notification introuvable")
    @GetMapping("/{id}")
    public NotificationResponse findById(@PathVariable Long id, Authentication auth) {
        log.info("[NOTIFICATION:{}] GET /api/notifications/{}", port, id);
        Notification n = service.findById(id);
        boolean mine = n.getRecipientId().equals(auth.getName()) || Notification.ALL_USERS.equals(n.getRecipientId());
        if (!mine && !isStaff(auth)) {
            throw new AccessDeniedException("Notification d'un autre utilisateur");
        }
        return NotificationResponse.of(n);
    }

    @Operation(summary = "Notifications d'un utilisateur (personnelles + diffusees)")
    @ApiResponse(responseCode = "403", description = "Un etudiant ne peut lire que ses propres notifications")
    @PreAuthorize("#userId == authentication.name or hasAnyRole('TEACHER', 'ADMIN')")
    @GetMapping("/user/{userId}")
    public List<NotificationResponse> findForUser(@PathVariable String userId) {
        log.info("[NOTIFICATION:{}] GET /api/notifications/user/{}", port, userId);
        return service.findForUser(userId).stream().map(NotificationResponse::of).toList();
    }

    @Operation(summary = "Marquer une notification comme lue")
    @PatchMapping("/{id}/read")
    public NotificationResponse markAsRead(@PathVariable Long id) {
        return NotificationResponse.of(service.markAsRead(id));
    }

    @Operation(summary = "Supprimer une notification")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    private static boolean isStaff(Authentication auth) {
        return auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_TEACHER") || a.getAuthority().equals("ROLE_ADMIN"));
    }
}
