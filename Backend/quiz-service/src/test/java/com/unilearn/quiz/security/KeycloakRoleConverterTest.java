package com.unilearn.quiz.security;

import com.unilearn.quiz.config.KeycloakRoleConverter;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRoleConverterTest {

    private static Jwt.Builder token() {
        return Jwt.withTokenValue("t").header("alg", "RS256").claim("preferred_username", "etu-001");
    }

    @Test
    void realmRolesBecomeSpringRoles() {
        Jwt jwt = token().claim("realm_access", Map.of("roles", List.of("STUDENT", "teacher"))).build();

        assertThat(new KeycloakRoleConverter().convert(jwt))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_STUDENT", "ROLE_TEACHER");
    }

    @Test
    void noRealmAccessGivesNoRole() {
        assertThat(new KeycloakRoleConverter().convert(token().build())).isEmpty();
    }

    @Test
    void principalNameIsTheKeycloakUsername() {
        Jwt jwt = token().claim("realm_access", Map.of("roles", List.of("STUDENT"))).build();

        assertThat(KeycloakRoleConverter.jwtAuthenticationConverter().convert(jwt).getName()).isEqualTo("etu-001");
    }
}
