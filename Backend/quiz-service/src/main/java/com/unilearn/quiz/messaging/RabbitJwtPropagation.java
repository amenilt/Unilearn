package com.unilearn.quiz.messaging;

import com.unilearn.quiz.config.KeycloakRoleConverter;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Propagation du jeton Keycloak dans les appels ASYNCHRONES (RabbitMQ).
 *
 *  Publication : le jeton de l'utilisateur qui a declenche l'evenement part dans l'en-tete
 *                AMQP "Authorization" de chaque message (ex. quiz.completed publie quand etu-001 soumet).
 *  Reception   : avant d'appeler le @RabbitListener, le jeton recu est VERIFIE (signature + iss)
 *                puis place dans le SecurityContext. Le listener s'execute donc "au nom de" l'utilisateur,
 *                et un appel Feign fait depuis le listener emporte ce jeton (voir FeignConfig).
 *                Jeton absent, expire ou invalide : le message est traite sans identite (journalise).
 */
@Configuration
public class RabbitJwtPropagation {
    public static final String AUTHORIZATION_HEADER = HttpHeaders.AUTHORIZATION;
    private static final Logger log = LoggerFactory.getLogger(RabbitJwtPropagation.class);

    /** Cote publication : ajoute l'en-tete Authorization a tous les messages envoyes par le RabbitTemplate. */
    @Bean
    public RabbitTemplateCustomizer jwtHeaderOnPublish() {
        return template -> template.addBeforePublishPostProcessors(RabbitJwtPropagation::addCurrentToken);
    }

    /** Cote reception : la fabrique des @RabbitListener recoit le conseil qui restaure l'identite. */
    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory,
            JwtDecoder jwtDecoder) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        // Les listeners recoivent le Message brut et lisent le JSON eux-memes (EventPayloadReader) :
        // pas de conversion Jackson ici, sinon l'en-tete __TypeId__ d'un autre service (MS1, MS3, MS5)
        // designe une classe inconnue de MS2 et le message est rejete.
        factory.setMessageConverter(new SimpleMessageConverter());
        factory.setAdviceChain(new JwtListenerAdvice(jwtDecoder));
        return factory;
    }

    static Message addCurrentToken(Message message) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            message.getMessageProperties().setHeader(AUTHORIZATION_HEADER, "Bearer " + jwtAuth.getToken().getTokenValue());
        }
        return message;
    }

    /** Conseil (AOP) execute autour de chaque livraison de message a un @RabbitListener. */
    static class JwtListenerAdvice implements MethodInterceptor {
        private final JwtDecoder jwtDecoder;

        JwtListenerAdvice(JwtDecoder jwtDecoder) {
            this.jwtDecoder = jwtDecoder;
        }

        @Override
        public Object invoke(MethodInvocation invocation) throws Throwable {
            Message message = findMessage(invocation.getArguments());
            AbstractAuthenticationToken authentication = message == null ? null : authenticate(message);
            if (authentication == null) {
                return invocation.proceed();
            }
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            try {
                log.info("[RabbitMQ] message {} traite pour le compte de {} {}",
                        message.getMessageProperties().getReceivedRoutingKey(),
                        authentication.getName(), authentication.getAuthorities());
                return invocation.proceed();
            } finally {
                SecurityContextHolder.clearContext();
            }
        }

        private AbstractAuthenticationToken authenticate(Message message) {
            // un JWT depasse souvent 1024 octets : RabbitMQ le livre alors comme LongString, pas String
            Object header = message.getMessageProperties().getHeader(AUTHORIZATION_HEADER);
            String value = header == null ? null : header.toString();
            if (value == null || !value.startsWith("Bearer ")) {
                log.info("[RabbitMQ] message {} sans jeton : traitement sans identite utilisateur",
                        message.getMessageProperties().getReceivedRoutingKey());
                return null;
            }
            try {
                Jwt jwt = jwtDecoder.decode(value.substring("Bearer ".length()).trim());
                return KeycloakRoleConverter.jwtAuthenticationConverter().convert(jwt);
            } catch (JwtException exception) {
                log.warn("[RabbitMQ] jeton du message refuse ({}) : traitement sans identite utilisateur",
                        exception.getMessage());
                return null;
            }
        }

        private static Message findMessage(Object[] arguments) {
            if (arguments == null) {
                return null;
            }
            for (Object argument : arguments) {
                if (argument instanceof Message message) {
                    return message;
                }
            }
            return null;
        }
    }
}
