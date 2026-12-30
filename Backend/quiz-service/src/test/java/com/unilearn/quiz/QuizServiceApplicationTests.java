package com.unilearn.quiz;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.profiles.active=h2",
        "eureka.client.enabled=false",
        // pas de RabbitMQ pendant les tests : les listeners ne demarrent pas
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
class QuizServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
