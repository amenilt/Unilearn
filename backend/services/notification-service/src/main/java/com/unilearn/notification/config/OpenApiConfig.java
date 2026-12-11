package com.unilearn.notification.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI notificationOpenApi() {
        return new OpenAPI()
                .info(new Info().title("UniLearn - Notification Service")
                        .description("Notifications du forum : OpenFeign (synchrone) et RabbitMQ (asynchrone)")
                        .version("1.0.0"))
                // URL relative : fonctionne en direct (8095) et via la Gateway (8080)
                .servers(List.of(new Server().url("/")));
    }
}
