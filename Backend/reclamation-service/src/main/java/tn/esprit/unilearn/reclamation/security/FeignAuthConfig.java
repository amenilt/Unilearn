package tn.esprit.unilearn.reclamation.security;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Propagation du jeton dans les appels Feign.
 * Quand MS3 appelle un autre microservice, la requete sortante emporte le jeton de l'utilisateur
 * (meme en-tete Authorization), sinon un service securise repondrait 401.
 */
@Configuration
public class FeignAuthConfig {

    @Bean
    RequestInterceptor bearerTokenRelay() {
        return template -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
                String auth = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                if (auth != null && auth.startsWith("Bearer ")) {
                    template.header(HttpHeaders.AUTHORIZATION, auth);
                }
            }
        };
    }
}
