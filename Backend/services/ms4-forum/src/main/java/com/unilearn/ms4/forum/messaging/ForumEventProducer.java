package com.unilearn.ms4.forum.messaging;

import com.unilearn.ms4.forum.entity.Answer;
import com.unilearn.ms4.forum.entity.Question;
import com.unilearn.ms4.forum.messaging.ForumEvents.AnswerAccepted;
import com.unilearn.ms4.forum.messaging.ForumEvents.QuestionCreated;
import com.unilearn.ms4.forum.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** Chapitre 7 : producteur RabbitMQ (evenements JSON sur l'exchange topic de l'equipe). */
@Service
public class ForumEventProducer {

    private static final Logger log = LoggerFactory.getLogger(ForumEventProducer.class);

    /** En-tete AMQP qui transporte le jeton (chapitre 8 : propagation du jeton en asynchrone). */
    public static final String AUTHORIZATION_HEADER = "Authorization";

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final String questionCreatedKey;
    private final String answerAcceptedKey;

    public ForumEventProducer(RabbitTemplate rabbitTemplate,
                              @Value("${forum.events.exchange:unilearn.events}") String exchange,
                              @Value("${forum.events.question-created-key:forum.question.created}") String questionCreatedKey,
                              @Value("${forum.events.answer-accepted-key:forum.answer.accepted}") String answerAcceptedKey) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.questionCreatedKey = questionCreatedKey;
        this.answerAcceptedKey = answerAcceptedKey;
    }

    /** forum.question.created */
    public void questionCreee(Question q) {
        String message = "Nouvelle question sur le forum : " + q.getTitle() + " (cours " + q.getCourseId() + ")";
        publier(questionCreatedKey, new QuestionCreated(q.getId(), q.getCourseId(), q.getAuthorId(),
                q.getTitle(), message, Instant.now().toString()));
    }

    /** forum.answer.accepted : MS5 donne +5 points et le badge "Bon samaritain" a l'auteur de la reponse. */
    public void reponseAcceptee(Question q, Answer a, String acceptedBy) {
        publier(answerAcceptedKey, new AnswerAccepted(q.getId(), a.getId(), a.getAuthorId(), acceptedBy,
                q.getCourseId(), Instant.now().toString()));
    }

    private void publier(String routingKey, Object event) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, event, amqpMessage -> {
                CurrentUser.bearerToken().ifPresent(token ->
                        amqpMessage.getMessageProperties().setHeader(AUTHORIZATION_HEADER, "Bearer " + token));
                return amqpMessage;
            });
            log.info("Evenement publie sur RabbitMQ ({} / {}) : {}", exchange, routingKey, event);
        } catch (AmqpException e) {
            // RabbitMQ arrete : l'operation reste enregistree dans MongoDB
            log.warn("RabbitMQ indisponible, evenement {} non publie ({})", routingKey, e.getMessage());
        }
    }
}
