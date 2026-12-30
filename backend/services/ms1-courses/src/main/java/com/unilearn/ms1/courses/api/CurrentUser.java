package com.unilearn.ms1.courses.api;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Reads the identity of the caller from the Keycloak token.
 *
 * All UniLearn services share the Keycloak username (etu-001, ens-010) as user id, so it is
 * preferred over the technical "sub" claim, which is a random UUID in Keycloak.
 */
final class CurrentUser {

    private CurrentUser() {
    }

    static String id(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
            String username = jwtAuthentication.getToken().getClaimAsString("preferred_username");
            return username == null || username.isBlank()
                    ? jwtAuthentication.getToken().getSubject()
                    : username;
        }
        return authentication.getName();
    }

    static boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority -> authority.equals("ROLE_" + role));
    }
}
