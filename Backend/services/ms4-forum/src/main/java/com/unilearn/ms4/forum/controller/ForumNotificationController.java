package com.unilearn.ms4.forum.controller;

import com.unilearn.ms4.forum.client.NotificationClient;
import com.unilearn.ms4.forum.client.NotificationDtos.NotificationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Chapitre 6 : demonstration de l'appel synchrone MS4 -> notification-service (OpenFeign).
 * Les erreurs distantes (404, service arrete...) sont traduites par GlobalExceptionHandler.
 */
@RestController
@RequestMapping("/api/forum/notifications")
@Tag(name = "Notifications (OpenFeign)", description = "Appels synchrones vers notification-service via Eureka")
public class ForumNotificationController {

    private final NotificationClient client;

    public ForumNotificationController(NotificationClient client) {
        this.client = client;
    }

    @Operation(summary = "Notifications d'un utilisateur (appel Feign)")
    @ApiResponse(responseCode = "200", description = "Liste renvoyee par notification-service")
    @ApiResponse(responseCode = "503", description = "notification-service indisponible")
    @GetMapping("/user/{userId}")
    public List<NotificationResponse> forUser(@PathVariable String userId) {
        return client.findForUser(userId);
    }

    @Operation(summary = "Une notification par ID (appel Feign)")
    @ApiResponse(responseCode = "404", description = "Notification introuvable dans notification-service")
    @ApiResponse(responseCode = "503", description = "notification-service indisponible")
    @GetMapping("/{id}")
    public NotificationResponse byId(@PathVariable Long id) {
        return client.findById(id);
    }
}
