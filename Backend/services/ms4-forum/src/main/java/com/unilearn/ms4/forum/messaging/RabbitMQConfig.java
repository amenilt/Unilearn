package com.unilearn.ms4.forum.messaging;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chapitre 7 (plateforme commune) : MS4 publie ses evenements sur l'exchange topic de l'equipe
 * "unilearn.events" (convention de routing key &lt;service&gt;.&lt;evenement&gt;) :
 * <ul>
 *   <li>forum.question.created : nouvelle question</li>
 *   <li>forum.answer.accepted : reponse acceptee, consommee par MS5 (+5 points, badge "Bon samaritain")</li>
 * </ul>
 * Les messages sont en JSON (Jackson2JsonMessageConverter), comme le reste de l'equipe.
 */
@Configuration
public class RabbitMQConfig {

    @Bean
    public TopicExchange unilearnEventsExchange(@Value("${forum.events.exchange:unilearn.events}") String name) {
        return new TopicExchange(name, true, false);
    }

    /** RabbitTemplate (auto-configure par Spring Boot) utilise ce convertisseur : objets Java -> JSON. */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
