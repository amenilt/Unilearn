package com.unilearn.quiz.messaging;

import com.unilearn.quiz.service.DisputeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Fonction asynchrone n°3 : MS3 rend sa decision sur une reclamation.
 * Si c'est une contestation de note creee par MS2, la decision est appliquee :
 * acceptee -> la tentative est annulee et l'etudiant peut repasser le quiz ; refusee -> la note est confirmee.
 */
@Component
public class ClaimEventsListener {
    private static final Logger log = LoggerFactory.getLogger(ClaimEventsListener.class);

    private final DisputeService disputeService;
    private final EventPayloadReader reader;

    public ClaimEventsListener(DisputeService disputeService, EventPayloadReader reader) {
        this.disputeService = disputeService;
        this.reader = reader;
    }

    @RabbitListener(queues = MessagingNames.QUEUE_CLAIM_RESOLVED)
    public void onClaimResolved(Message message) {
        ClaimResolvedEvent event = reader.read(message, ClaimResolvedEvent.class);
        String outcome = disputeService.applyClaimDecision(event);
        log.info("[RabbitMQ] {} recu pour la reclamation {} ({}) : {}",
                MessagingNames.CLAIM_RESOLVED, event.claimId(), event.status(), outcome);
    }
}
