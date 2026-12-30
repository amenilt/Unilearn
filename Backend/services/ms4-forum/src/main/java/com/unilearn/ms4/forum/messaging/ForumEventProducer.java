package com.unilearn.ms4.forum.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.unilearn.ms4.forum.security.CurrentUser;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Chapitre 7 : producteur RabbitMQ (publication asynchrone d'un message texte). */
@Service
public class ForumEventProducer {

    private static final Logger log = LoggerFactory.getLogger(ForumEventProducer.class);

    /** En-tete AMQP qui transporte le jeton (lu par notification-service). */
    public static final String AUTHORIZATION_HEADER = "Authorization";

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final String routingKey;

    public ForumEventProducer(RabbitTemplate rabbitTemplate,
                              @Value("${forum.events.exchange:unilearn.events}") String exchange,
                              @Value("${forum.events.question-created-key:forum.question.created}") String routingKey) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.routingKey = routingKey;
    }

    public void envoyerNotification(String message) {
        try {
            // exchange topic de l'equipe (unilearn.events), routing key forum.question.created.
            // Chapitre 8 : le JWT de l'utilisateur voyage dans l'en-tete "Authorization" du message
            // (propagation du jeton dans les appels asynchrones).
            rabbitTemplate.convertAndSend(exchange, routingKey, message, amqpMessage -> {
                CurrentUser.bearerToken().ifPresent(token ->
                        amqpMessage.getMessageProperties().setHeader(AUTHORIZATION_HEADER, "Bearer " + token));
                return amqpMessage;
            });
            System.out.println("Evenement publie sur RabbitMQ (" + exchange + " / " + routingKey + ") : " + message);
        } catch (AmqpException e) {
            // RabbitMQ arrete : la question reste enregistree dans MongoDB
            log.warn("RabbitMQ indisponible, message non publie : {} ({})", message, e.getMessage());
        }
    }
}
