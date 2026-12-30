package com.unilearn.quiz.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Lit le JSON d'un message quel que soit son content-type (publie par un autre service,
 * ou a la main depuis l'interface RabbitMQ). Un message illisible est rejete sans
 * etre remis en file, pour eviter une boucle infinie de relivraison.
 */
@Component
public class EventPayloadReader {
    private final ObjectMapper objectMapper;

    public EventPayloadReader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public <T> T read(Message message, Class<T> type) {
        try {
            return objectMapper.readValue(message.getBody(), type);
        } catch (IOException exception) {
            throw new AmqpRejectAndDontRequeueException("Message illisible pour " + type.getSimpleName(), exception);
        }
    }
}
