package tn.esprit.unilearn.reclamation.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Securite de MS3 avec Keycloak (OAuth2 Resource Server).
 * MS3 n'affiche pas de page de connexion : il verifie seulement le jeton JWT recu dans
 * l'en-tete "Authorization: Bearer ..." (signature, expiration) grace aux cles publiques de Keycloak.
 *
 * Active avec unilearn.security.enabled=true (dans Docker). En local sans Keycloak, tout reste ouvert.
 *
 * Regles :
 *  - publics : actuator, swagger, /hello, /fair-play (appel interne de MS5)
 *  - changer le statut ou voir le dossier d'un etudiant : TEACHER ou ADMIN
 *  - supprimer : ADMIN
 *  - tout le reste : un utilisateur connecte (STUDENT, TEACHER ou ADMIN)
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    @ConditionalOnProperty(name = "unilearn.security.enabled", havingValue = "true")
    SecurityFilterChain securedChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                                "/api/claims/hello", "/api/claims/fair-play/**").permitAll()
                        .requestMatchers(HttpMethod.PATCH, "/api/claims/*/status").hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/claims/dossier").hasAnyRole("TEACHER", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/claims/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakRoles())));
        return http.build();
    }

    /** Sans Keycloak (lancement local) : aucune restriction, comme avant. */
    @Bean
    @ConditionalOnProperty(name = "unilearn.security.enabled", havingValue = "false", matchIfMissing = true)
    SecurityFilterChain openChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable()).authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }

    /**
     * Keycloak met les roles dans le jeton sous realm_access.roles (ex. ["STUDENT"]).
     * Spring attend des autorites "ROLE_..." : STUDENT devient ROLE_STUDENT, donc hasRole("STUDENT") marche.
     */
    static Converter<Jwt, AbstractAuthenticationToken> keycloakRoles() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
            if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
                return List.<GrantedAuthority>of();
            }
            return roles.stream()
                    .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r.toString().toUpperCase()))
                    .toList();
        });
        converter.setPrincipalClaimName("preferred_username"); // ex. etu-001
        return converter;
    }
}
