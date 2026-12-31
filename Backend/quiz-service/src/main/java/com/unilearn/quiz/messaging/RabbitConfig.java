package com.unilearn.quiz.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Declaration RabbitMQ de MS2 : l'exchange partage, les files que MS2 consomme
 * et le convertisseur JSON des messages publies.
 */
@Configuration
public class RabbitConfig {

    @Bean
    public TopicExchange unilearnExchange() {
        return new TopicExchange(MessagingNames.EXCHANGE, true, false);
    }

    @Bean
    public Declarables ms2Queues(TopicExchange unilearnExchange) {
        Queue courseArchived = QueueBuilder.durable(MessagingNames.QUEUE_COURSE_ARCHIVED).build();
        Queue claimResolved = QueueBuilder.durable(MessagingNames.QUEUE_CLAIM_RESOLVED).build();
        Binding b1 = BindingBuilder.bind(courseArchived).to(unilearnExchange).with(MessagingNames.COURSE_ARCHIVED);
        Binding b2 = BindingBuilder.bind(claimResolved).to(unilearnExchange).with(MessagingNames.CLAIM_RESOLVED);
        Queue claimStatusChanged = QueueBuilder.durable(MessagingNames.QUEUE_CLAIM_STATUS_CHANGED).build();
        Binding b3 = BindingBuilder.bind(claimStatusChanged).to(unilearnExchange)
                .with(MessagingNames.CLAIM_STATUS_CHANGED);
        return new Declarables(courseArchived, claimResolved, claimStatusChanged, b1, b2, b3);
    }

    /** Les evenements publies partent en JSON (dates ISO-8601 grace a l'ObjectMapper de Spring). */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
