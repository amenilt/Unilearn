package com.unilearn.quiz.config;

import feign.RequestInterceptor;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Active les clients OpenFeign (MS1, MS3, MS4).
 * Placee dans une classe de configuration (et pas sur QuizServiceApplication)
 * pour que les tests @WebMvcTest ne chargent pas les clients Feign.
 */
@Configuration
@EnableFeignClients(basePackages = "com.unilearn.quiz.feignClient")
public class FeignConfig {

    /**
     * Propagation du jeton dans les appels SYNCHRONES : le jeton Keycloak de l'utilisateur courant
     * (lu dans le SecurityContext) part sur chaque appel Feign. Sans lui, MS1 / MS3 / MS4 repondraient 401.
     * Fonctionne aussi dans un listener RabbitMQ : RabbitJwtPropagation y remet le jeton recu avec le message.
     */
    @Bean
    public RequestInterceptor bearerTokenInterceptor() {
        return template -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken jwtAuth) {
                template.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAuth.getToken().getTokenValue());
            }
        };
    }
}
