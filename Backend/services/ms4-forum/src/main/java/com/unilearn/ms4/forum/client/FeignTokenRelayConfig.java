package com.unilearn.ms4.forum.client;

import com.unilearn.ms4.forum.security.CurrentUser;
import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;

/**
 * Chapitre 8 : propagation du jeton dans les appels synchrones.
 * Chaque appel Feign vers notification-service reprend le JWT de l'utilisateur courant.
 */
@Configuration
public class FeignTokenRelayConfig {

    @Bean
    RequestInterceptor bearerTokenRelay() {
        return template -> {
            if (!template.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
                CurrentUser.bearerToken().ifPresent(token ->
                        template.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
            }
        };
    }
}
