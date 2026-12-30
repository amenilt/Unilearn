package com.unilearn.quiz.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * MS2 = resource server OAuth2 : chaque requete doit porter un jeton Keycloak valide
 * (signature + claim iss verifies grace a application.yml), puis les droits dependent du role.
 *
 *  STUDENT : passer un quiz, contester une note, voir les quiz de ses cours
 *  TEACHER : creer / modifier un quiz, ajouter une question, lire le rapport
 *  ADMIN   : seul autorise a supprimer (DELETE)
 *  Sans jeton -> 401 ; jeton valide mais role insuffisant -> 403.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // console H2 (profil h2) affichee dans une frame
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .authorizeHttpRequests(auth -> auth
                        // public : supervision, documentation, console H2, imitations de MS1/MS3/MS4 (profil demo)
                        .requestMatchers("/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                                "/h2-console/**", "/demo-stubs/ms1/**", "/demo-stubs/ms3/**", "/demo-stubs/ms4/**",
                                "/api/quizzes/instance-info").permitAll()
                        // ADMIN : suppression
                        .requestMatchers(HttpMethod.DELETE, "/api/**").hasRole("ADMIN")
                        // STUDENT : passer un quiz, contester une note, mes cours
                        .requestMatchers(HttpMethod.POST, "/api/quizzes/*/submit").hasAnyRole("STUDENT", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/attempts/*/disputes").hasAnyRole("STUDENT", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/quizzes/my-courses").hasAnyRole("STUDENT", "ADMIN")
                        // TEACHER : creer / modifier, rapport et resultats d'un quiz
                        .requestMatchers(HttpMethod.POST, "/api/quizzes", "/api/quizzes/*/questions").hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/quizzes/**").hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/quizzes/*/report", "/api/quizzes/*/results").hasAnyRole("TEACHER", "ADMIN")
                        // le reste (lectures, corrige pour MS5, evenements de demo) : tout utilisateur connecte
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(KeycloakRoleConverter.jwtAuthenticationConverter())));
        return http.build();
    }

    /**
     * Decodeur des jetons : verifie la SIGNATURE (cles publiques de Keycloak, jwk-set-uri)
     * et le claim ISS (doit valoir issuer-uri, ex. http://localhost:8180/realms/unilearn),
     * ainsi que les dates d'expiration. Declare ici pour etre aussi disponible hors contexte web
     * (listeners RabbitMQ, tests). Les cles ne sont telechargees qu'au premier jeton recu.
     */
    @Bean
    JwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri,
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuerUri) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuerUri));
        return decoder;
    }
}
