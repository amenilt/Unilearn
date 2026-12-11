package com.unilearn.notification.config;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chapitre 7 : declaration de la queue cote consommateur.
 * Le service de notification est demarre avant MS4 pour que forumQueue existe deja.
 */
@Configuration
public class RabbitMQConfig {

    public static final String FORUM_QUEUE = "forumQueue";

    @Bean
    public Queue forumQueue() {
        // durable = true : la definition de la queue survit au redemarrage du broker
        return new Queue(FORUM_QUEUE, true);
    }
}
