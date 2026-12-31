package com.unilearn.ms1.courses.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Producer. The message leaves after the commit: nothing is announced for a change that was not saved.
 * If RabbitMQ is stopped, the course is still updated and the lost message is written in the logs.
 */
@Component
public class CourseEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(CourseEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public CourseEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(CourseStatusChanged change) {
        String routingKey = switch (change.status()) {
            case PUBLISHED -> MessagingNames.COURSE_PUBLISHED;
            case ARCHIVED -> MessagingNames.COURSE_ARCHIVED;
            case DRAFT -> null;
        };
        if (routingKey == null) {
            return;
        }
        try {
            rabbitTemplate.convertAndSend(MessagingNames.EXCHANGE, routingKey, change.event());
            log.info("[RabbitMQ] {} sent: course {} ({})", routingKey, change.event().courseId(), change.event().title());
        } catch (AmqpException exception) {
            log.warn("[RabbitMQ] unavailable, {} not sent for course {}: {}",
                    routingKey, change.event().courseId(), exception.getMessage());
        }
    }
}
