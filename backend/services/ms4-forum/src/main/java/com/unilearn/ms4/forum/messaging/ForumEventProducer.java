package com.unilearn.ms4.forum.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.unilearn.ms4.forum.security.CurrentUser;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/** Chapitre 7 : producteur RabbitMQ (publication asynchrone d'un message texte). */
@Service
public class ForumEventProducer {

    private static final Logger log = LoggerFactory.getLogger(ForumEventProducer.class);

    /** En-tete AMQP qui transporte le jeton (lu par notification-service). */
    public static final String AUTHORIZATION_HEADER = "Authorization";

    private final RabbitTemplate rabbitTemplate;

    public ForumEventProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void envoyerNotification(String message) {
        try {
            // exchange par defaut -> routee vers la queue qui porte ce nom.
            // Chapitre 8 : le JWT de l'utilisateur voyage dans l'en-tete "Authorization" du message
            // (propagation du jeton dans les appels asynchrones).
            rabbitTemplate.convertAndSend(RabbitMQConfig.FORUM_QUEUE, message, amqpMessage -> {
                CurrentUser.bearerToken().ifPresent(token ->
                        amqpMessage.getMessageProperties().setHeader(AUTHORIZATION_HEADER, "Bearer " + token));
                return amqpMessage;
            });
            System.out.println("Notification envoyee a RabbitMQ : " + message);
        } catch (AmqpException e) {
            // RabbitMQ arrete : la question reste enregistree dans MongoDB
            log.warn("RabbitMQ indisponible, message non publie : {} ({})", message, e.getMessage());
        }
    }
}
