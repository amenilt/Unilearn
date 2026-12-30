package com.unilearn.quiz.messaging;

import org.aopalliance.intercept.MethodInvocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RabbitJwtPropagationTest {

    private static Jwt jwt(String value) {
        return Jwt.withTokenValue(value).header("alg", "RS256")
                .claim("preferred_username", "etu-001")
                .claim("realm_access", Map.of("roles", List.of("STUDENT")))
                .build();
    }

    private static Message message(String authorization) {
        MessageProperties properties = new MessageProperties();
        properties.setReceivedRoutingKey(MessagingNames.CLAIM_RESOLVED);
        if (authorization != null) {
            properties.setHeader(RabbitJwtPropagation.AUTHORIZATION_HEADER, authorization);
        }
        return new Message("{}".getBytes(), properties);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void publishedMessageCarriesTheTokenOfTheCurrentUser() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt("abc")));

        Message sent = RabbitJwtPropagation.addCurrentToken(message(null));

        assertThat((String) sent.getMessageProperties().getHeader("Authorization")).isEqualTo("Bearer abc");
    }

    @Test
    void publishedMessageWithoutUserHasNoToken() {
        Message sent = RabbitJwtPropagation.addCurrentToken(message(null));

        assertThat((Object) sent.getMessageProperties().getHeader("Authorization")).isNull();
    }

    @Test
    void listenerRunsAsTheUserOfTheMessageThenContextIsCleared() throws Throwable {
        JwtDecoder decoder = token -> jwt(token);
        AtomicReference<Authentication> seen = new AtomicReference<>();
        MethodInvocation invocation = mock(MethodInvocation.class);
        when(invocation.getArguments()).thenReturn(new Object[]{null, message("Bearer abc")});
        when(invocation.proceed()).thenAnswer(call -> {
            seen.set(SecurityContextHolder.getContext().getAuthentication());
            return null;
        });

        new RabbitJwtPropagation.JwtListenerAdvice(decoder).invoke(invocation);

        assertThat(seen.get().getName()).isEqualTo("etu-001");
        assertThat(seen.get().getAuthorities()).extracting(Object::toString).containsExactly("ROLE_STUDENT");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void invalidTokenIsIgnoredAndMessageStillProcessed() throws Throwable {
        JwtDecoder decoder = token -> {
            throw new BadJwtException("expire");
        };
        AtomicReference<Authentication> seen = new AtomicReference<>();
        MethodInvocation invocation = mock(MethodInvocation.class);
        when(invocation.getArguments()).thenReturn(new Object[]{null, message("Bearer vieux")});
        when(invocation.proceed()).thenAnswer(call -> {
            seen.set(SecurityContextHolder.getContext().getAuthentication());
            return "traite";
        });

        Object result = new RabbitJwtPropagation.JwtListenerAdvice(decoder).invoke(invocation);

        assertThat(result).isEqualTo("traite");
        assertThat(seen.get()).isNull();
    }
}
