package com.unilearn.ms4.forum.messaging;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chapitre 7 : nom de la queue partagee avec notification-service.
 * La queue est aussi declaree ici (meme definition durable) : si MS4 publie alors que
 * notification-service n'a jamais demarre, le message n'est pas perdu (non route).
 */
@Configuration
public class RabbitMQConfig {

    public static final String FORUM_QUEUE = "forumQueue";

    @Bean
    public Queue forumQueue() {
        return new Queue(FORUM_QUEUE, true);
    }
}
