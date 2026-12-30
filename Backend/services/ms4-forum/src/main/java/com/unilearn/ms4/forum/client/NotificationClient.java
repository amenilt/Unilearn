package com.unilearn.ms4.forum.client;

import com.unilearn.ms4.forum.client.NotificationDtos.NotificationRequest;
import com.unilearn.ms4.forum.client.NotificationDtos.NotificationResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * Chapitre 6 : client OpenFeign vers notification-service.
 * name = nom enregistre dans Eureka : l'URL reelle (host:port) est resolue par Eureka
 * et le Spring Cloud LoadBalancer repartit les appels entre les instances.
 */
@FeignClient(name = "notification-service")
public interface NotificationClient {

    @PostMapping("/api/notifications")
    NotificationResponse create(@RequestBody NotificationRequest request);

    @GetMapping("/api/notifications/{id}")
    NotificationResponse findById(@PathVariable("id") Long id);

    @GetMapping("/api/notifications/user/{userId}")
    List<NotificationResponse> findForUser(@PathVariable("userId") String userId);
}
