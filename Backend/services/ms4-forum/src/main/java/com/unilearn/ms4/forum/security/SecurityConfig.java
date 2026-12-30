package com.unilearn.ms4.forum.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Chapitre 8 : MS4 est un OAuth2 Resource Server.
 * Chaque requete doit porter un JWT Keycloak valide (signature + claim iss) ;
 * la securite ne repose pas uniquement sur la Gateway (defense en profondeur).
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] PUBLIC = {
            "/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
            "/api/questions/hello"   // test du load balancing (Gateway)
    };

    /** Comme les autres services de la plateforme : false en local, true dans Docker. */
    @Value("${unilearn.security.enabled:true}")
    private boolean securityEnabled;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        if (!securityEnabled) {
            // mode developpement sans Keycloak : tout est ouvert, l'auteur vient du corps de la requete
            return http.csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .build();
        }
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC).permitAll()
                        // lecture : tout utilisateur connecte
                        .requestMatchers(HttpMethod.GET, "/api/questions/**", "/api/questions")
                        .hasAnyRole("STUDENT", "TEACHER", "ADMIN")
                        // accepter une reponse : enseignant ou admin
                        .requestMatchers(HttpMethod.PATCH, "/api/answers/*/accept").hasAnyRole("TEACHER", "ADMIN")
                        // supprimer : admin uniquement
                        .requestMatchers(HttpMethod.DELETE, "/api/questions/**", "/api/answers/**").hasRole("ADMIN")
                        // poser une question, repondre, voter, modifier
                        .requestMatchers("/api/questions/**", "/api/questions", "/api/answers/**")
                        .hasAnyRole("STUDENT", "TEACHER", "ADMIN")
                        .requestMatchers("/api/forum/notifications/**").authenticated()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(rs -> rs.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
        // nom de l'utilisateur = preferred_username (student1, teacher1...) au lieu du "sub"
        converter.setPrincipalClaimName("preferred_username");
        return converter;
    }
}
