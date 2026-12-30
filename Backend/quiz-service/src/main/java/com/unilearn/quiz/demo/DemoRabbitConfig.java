package com.unilearn.quiz.demo;

import com.unilearn.quiz.messaging.MessagingNames;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * PROFIL demo : une file d'observation abonnee a quiz.completed.
 * Elle permet de VOIR les messages publies par MS2 dans l'interface RabbitMQ
 * (Queues > demo.quiz-completed > Get messages) meme si MS5 n'est pas lance.
 */
@Configuration
@Profile("demo")
public class DemoRabbitConfig {

    @Bean
    public Declarables demoQuizCompletedQueue(TopicExchange unilearnExchange) {
        Queue queue = QueueBuilder.durable("demo.quiz-completed").build();
        Binding binding = BindingBuilder.bind(queue).to(unilearnExchange).with(MessagingNames.QUIZ_COMPLETED);
        return new Declarables(queue, binding);
    }
}
