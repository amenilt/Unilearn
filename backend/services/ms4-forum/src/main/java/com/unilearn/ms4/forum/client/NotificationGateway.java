package com.unilearn.ms4.forum.client;

import com.unilearn.ms4.forum.client.NotificationDtos.NotificationRequest;
import com.unilearn.ms4.forum.client.NotificationDtos.NotificationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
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

    public NotificationGateway(NotificationClient client, CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        this.client = client;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public Optional<NotificationResponse> notifyQuietly(NotificationRequest request) {
        return circuitBreakerFactory.create("notification").run(
                () -> Optional.of(client.create(request)),
                error -> {
                    log.warn("[FALLBACK] notification-service indisponible, notification non envoyee ({}): {}",
                            request.recipientId(), error.getMessage());
                    return Optional.empty();
                });
    }
}
