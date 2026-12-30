package com.unilearn.ms4.forum.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Optional;

/** Acces a l'utilisateur Keycloak de la requete courante. */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** preferred_username du jeton (ex. student1), si la requete est authentifiee. */
    public static Optional<String> username() {
        return jwtAuthentication().map(JwtAuthenticationToken::getName);
    }

    /** Jeton brut, pour le propager vers les autres microservices (Feign, RabbitMQ). */
    public static Optional<String> bearerToken() {
        return jwtAuthentication().map(a -> a.getToken().getTokenValue());
    }

    /** L'auteur est celui du jeton ; la valeur du corps ne sert que sans authentification (tests). */
    public static String authorOr(String fromBody) {
        return username().orElse(fromBody);
    }

    private static Optional<JwtAuthenticationToken> jwtAuthentication() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof JwtAuthenticationToken jwt ? Optional.of(jwt) : Optional.empty();
    }
}
