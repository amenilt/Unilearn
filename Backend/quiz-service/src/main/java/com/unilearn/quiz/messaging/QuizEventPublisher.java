package com.unilearn.quiz.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Fonction asynchrone n°1 : publication de quiz.completed.
 * L'envoi a lieu APRES le commit de la tentative : on ne publie jamais un evenement
 * pour une tentative qui n'a finalement pas ete enregistree. Si RabbitMQ est arrete,
 * la tentative reste valide et l'erreur est journalisee (le score de l'etudiant n'est pas perdu).
 */
@Component
public class QuizEventPublisher {
    private static final Logger log = LoggerFactory.getLogger(QuizEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public QuizEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void publish(QuizCompletedEvent event) {
        try {
            rabbitTemplate.convertAndSend(MessagingNames.EXCHANGE, MessagingNames.QUIZ_COMPLETED, event);
            log.info("[RabbitMQ] {} publie : tentative {} etudiant {} score {}/{}",
                    MessagingNames.QUIZ_COMPLETED, event.attemptId(), event.studentId(), event.score(), event.maxScore());
        } catch (AmqpException exception) {
            log.warn("[RabbitMQ] indisponible, {} non publie pour la tentative {} : {}",
                    MessagingNames.QUIZ_COMPLETED, event.attemptId(), exception.getMessage());
        }
    }
}
