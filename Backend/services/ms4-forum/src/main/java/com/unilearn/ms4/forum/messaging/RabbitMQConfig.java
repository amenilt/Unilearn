package com.unilearn.ms4.forum.messaging;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chapitre 7 (plateforme commune) : MS4 publie ses evenements sur l'exchange topic de l'equipe
 * "unilearn.events", avec la routing key "forum.question.created" (convention <service>.<evenement>).
 * Chaque service interesse lie sa propre queue a cet exchange.
 */
@Configuration
public class RabbitMQConfig {

    @Bean
    public TopicExchange unilearnEventsExchange(@Value("${forum.events.exchange:unilearn.events}") String name) {
        return new TopicExchange(name, true, false);
    }
}
