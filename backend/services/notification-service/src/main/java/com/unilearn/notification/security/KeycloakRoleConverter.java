package com.unilearn.notification.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Convertit les roles Keycloak en roles Spring Security.
 * Keycloak : "realm_access": { "roles": ["student", ...] }  ->  Spring : ROLE_STUDENT
 * (meme convention que MS1 : hasRole("STUDENT"), hasRole("TEACHER"), hasRole("ADMIN")).
 */
public class KeycloakRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private static final java.util.Set<String> TECHNICAL_ROLES = java.util.Set.of("offline_access", "uma_authorization");

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        List<GrantedAuthority> authorities = new ArrayList<>();
        for (Object role : roles) {
            // on ignore les roles techniques ajoutes par Keycloak (offline_access, default-roles-...)
            if (role instanceof String name && !name.isBlank() && !TECHNICAL_ROLES.contains(name)
                    && !name.startsWith("default-roles-")) {
                authorities.add(new SimpleGrantedAuthority("ROLE_" + name.toUpperCase(Locale.ROOT)));
            }
        }
        return authorities;
    }
}
