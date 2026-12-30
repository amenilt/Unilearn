package com.unilearn.ms4.forum.client;

import com.unilearn.ms4.forum.client.NotificationDtos.NotificationRequest;
import com.unilearn.ms4.forum.client.NotificationDtos.NotificationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Appel synchrone protege par un Circuit Breaker (Resilience4j).
 * Si notification-service est arrete ou trop lent, la reponse du forum est quand meme
 * enregistree : seule la notification est perdue (fallback), le forum reste disponible.
 */
@Component
public class NotificationGateway {

    private static final Logger log = LoggerFactory.getLogger(NotificationGateway.class);

    private final NotificationClient client;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    /** false sur la plateforme commune : notification-service n'y est pas deploye. */
    @Value("${forum.notifications.enabled:true}")
    private boolean enabled = true;

    public NotificationGateway(NotificationClient client, CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.client = client;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public Optional<NotificationResponse> notifyQuietly(NotificationRequest request) {
        if (!enabled) {
            return Optional.empty();
        }
        // Le Circuit Breaker execute l'appel dans un autre thread : on y recopie le
        // SecurityContext pour que FeignTokenRelayConfig retrouve le jeton de l'utilisateur.
        SecurityContext context = SecurityContextHolder.getContext();
        return circuitBreakerFactory.create("notification").run(
                () -> {
                    SecurityContextHolder.setContext(context);
                    try {
                        return Optional.of(client.create(request));
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                },
                error -> {
                    log.warn("[FALLBACK] notification-service indisponible, notification non envoyee ({}): {}",
                            request.recipientId(), error.getMessage());
                    return Optional.empty();
                });
    }
}
