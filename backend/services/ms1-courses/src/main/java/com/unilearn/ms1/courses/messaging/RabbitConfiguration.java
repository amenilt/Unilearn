package com.unilearn.ms1.courses.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfiguration {

    /** Durable: the exchange survives a restart of RabbitMQ. Each consumer declares its own queue. */
    @Bean
    TopicExchange unilearnExchange() {
        return new TopicExchange(MessagingNames.EXCHANGE, true, false);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
