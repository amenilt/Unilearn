package tn.esprit.unilearn.reclamation.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envoi ASYNCHRONE vers RabbitMQ.
 * Les services publient un evenement Spring ; on ne l'envoie a RabbitMQ qu'APRES le commit
 * de la transaction (@TransactionalEventListener) : jamais de message pour une modification annulee.
 * Si RabbitMQ est arrete, la reclamation est quand meme enregistree (on journalise l'echec) :
 * c'est l'interet de l'asynchrone, MS3 ne depend pas de la disponibilite de MS5.
 */
@Component
public class ClaimEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(ClaimEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public ClaimEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener
    public void onStatusChanged(ClaimEvents.ClaimStatusChanged event) {
        send(ClaimEvents.RK_STATUS_CHANGED, event);
    }

    @TransactionalEventListener
    public void onEscalated(ClaimEvents.ClaimEscalated event) {
        send(ClaimEvents.RK_ESCALATED, event);
    }

    private void send(String routingKey, Object event) {
        try {
            rabbitTemplate.convertAndSend(ClaimEvents.EXCHANGE, routingKey, event);
            log.info("[RabbitMQ] publie {} : {}", routingKey, event);
        } catch (AmqpException e) {
            log.error("[RabbitMQ] echec de publication {} (RabbitMQ indisponible ?) : {}", routingKey, e.getMessage());
        }
    }
}
