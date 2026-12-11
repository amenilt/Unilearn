package com.unilearn.notification.consumer;

import com.unilearn.notification.config.RabbitMQConfig;
import com.unilearn.notification.service.NotificationService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

/** Chapitre 7 : consommateur RabbitMQ des evenements publies par MS4 Forum. */
@Service
public class ForumEventConsumer {

    private final NotificationService notificationService;

    public ForumEventConsumer(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @RabbitListener(queues = RabbitMQConfig.FORUM_QUEUE)
    public void recevoirNotification(String message) {
        System.out.println("===========================");
        System.out.println("  NOUVELLE NOTIFICATION    ");
        System.out.println("===========================");
        System.out.println(message);
        System.out.println("===========================");
        notificationService.saveBroadcast(message);
    }
}
