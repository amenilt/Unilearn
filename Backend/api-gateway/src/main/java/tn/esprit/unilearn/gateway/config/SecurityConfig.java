package tn.esprit.unilearn.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Securite de la Gateway (application REACTIVE / WebFlux) avec Keycloak.
 * La Gateway joue le role d'OAuth2 Resource Server : avant de router une requete vers un
 * microservice, elle verifie le jeton JWT (signature avec les cles de Keycloak, expiration).
 * Sans jeton valide -> 401, la requete n'atteint jamais le microservice.
 *
 * CORS : le front Angular (autre origine) a le droit d'appeler la Gateway.
 * Active avec unilearn.security.enabled=true (dans Docker).
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Value("${unilearn.cors.allowed-origins:http://localhost:4200,http://localhost:4300}")
    private String allowedOrigins;

    @Bean
    @ConditionalOnProperty(name = "unilearn.security.enabled", havingValue = "true")
    SecurityWebFilterChain securedChain(ServerHttpSecurity http) {
        http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(Customizer.withDefaults())
                .authorizeExchange(ex -> ex
                        .pathMatchers(HttpMethod.OPTIONS).permitAll()
                        .pathMatchers("/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                                "/webjars/**", "/reclamations/v3/api-docs", "/duels/v3/api-docs",
                                "/quiz/v3/api-docs", "/forum/v3/api-docs",
                                "/api/ai/v1/openapi.json", "/api/ai/health", "/api/ai/health/ready",
                                "/fallback/**", "/api/claims/hello").permitAll()
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()));
        return http.build();
    }

    /** Sans Keycloak (lancement local) : tout est ouvert, comme avant. */
    @Bean
    @ConditionalOnProperty(name = "unilearn.security.enabled", havingValue = "false", matchIfMissing = true)
    SecurityWebFilterChain openChain(ServerHttpSecurity http) {
        http.csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(Customizer.withDefaults())
                .authorizeExchange(ex -> ex.anyExchange().permitAll());
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(allowedOrigins.split(",")).map(String::trim).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("*"));
        cors.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }
}
