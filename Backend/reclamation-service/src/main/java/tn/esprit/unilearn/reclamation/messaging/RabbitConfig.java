package tn.esprit.unilearn.reclamation.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Configuration RabbitMQ de MS3.
 * - un exchange "topic" partage par toute l'equipe : unilearn.events
 * - une file pour MS3 : ms3.duel-disputed, liee a la cle duel.disputed
 * - les messages sont convertis en JSON (lisibles par MS5 en Node.js)
 */
@Configuration
public class RabbitConfig {

    @Bean
    TopicExchange unilearnExchange() {
        return new TopicExchange(ClaimEvents.EXCHANGE, true, false);
    }

    @Bean
    Queue duelDisputedQueue() {
        return QueueBuilder.durable(ClaimEvents.QUEUE_DUEL_DISPUTED).build();
    }

    @Bean
    Binding duelDisputedBinding(Queue duelDisputedQueue, TopicExchange unilearnExchange) {
        return BindingBuilder.bind(duelDisputedQueue).to(unilearnExchange).with(ClaimEvents.RK_DUEL_DISPUTED);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
