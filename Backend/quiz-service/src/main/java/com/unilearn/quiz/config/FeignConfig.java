package com.unilearn.quiz.config;

import feign.RequestInterceptor;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Active les clients OpenFeign (MS1, MS3, MS4).
 * Placee dans une classe de configuration (et pas sur QuizServiceApplication)
 * pour que les tests @WebMvcTest ne chargent pas les clients Feign.
 */
@Configuration
@EnableFeignClients(basePackages = "com.unilearn.quiz.feignClient")
public class FeignConfig {

    /**
     * Relais du jeton : l'en-tete Authorization (Bearer Keycloak) recu par MS2 est recopie
     * sur chaque appel Feign, pour que MS1 reconnaisse l'utilisateur et ses roles.
     * Dans un listener RabbitMQ il n'y a pas de requete HTTP : rien n'est ajoute.
     */
    @Bean
    public RequestInterceptor bearerTokenRelay() {
        return template -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
                String authorization = attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                if (authorization != null && !authorization.isBlank()) {
                    template.header(HttpHeaders.AUTHORIZATION, authorization);
                }
            }
        };
    }
}
