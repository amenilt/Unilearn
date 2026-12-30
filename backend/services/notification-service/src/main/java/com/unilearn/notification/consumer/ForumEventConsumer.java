package com.unilearn.notification.consumer;

import com.unilearn.notification.config.RabbitMQConfig;
import com.unilearn.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * Chapitre 7 : consommateur RabbitMQ des evenements publies par MS4 Forum.
 * Chapitre 8 : le message porte le JWT de l'auteur (en-tete "Authorization").
 * Le jeton est verifie comme pour une requete HTTP (signature, expiration, claim iss) ;
 * un message sans jeton valide est rejete (pas de remise en file).
 */
@Service
public class ForumEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(ForumEventConsumer.class);
    public static final String AUTHORIZATION_HEADER = "Authorization";

    private final NotificationService notificationService;
    private final JwtDecoder jwtDecoder;
    private final Converter<Jwt, ? extends AbstractAuthenticationToken> authenticationConverter;

    public ForumEventConsumer(NotificationService notificationService, JwtDecoder jwtDecoder,
                              Converter<Jwt, ? extends AbstractAuthenticationToken> authenticationConverter) {
        this.notificationService = notificationService;
        this.jwtDecoder = jwtDecoder;
        this.authenticationConverter = authenticationConverter;
    }

    @RabbitListener(queues = RabbitMQConfig.FORUM_QUEUE)
    public void recevoirNotification(Message amqpMessage) {
        String message = new String(amqpMessage.getBody(), StandardCharsets.UTF_8);
        // l'en-tete texte arrive sous forme de LongString : on le relit en String
        Object authorization = amqpMessage.getMessageProperties().getHeaders().get(AUTHORIZATION_HEADER);
        recevoirNotification(message, authorization == null ? null : authorization.toString());
    }

    /** Traitement du message texte et du jeton qu'il transporte. */
    public void recevoirNotification(String message, String authorization) {
        AbstractAuthenticationToken auth = authenticate(authorization);
        SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            System.out.println("===========================");
            System.out.println("  NOUVELLE NOTIFICATION    ");
            System.out.println("===========================");
            System.out.println(message);
            System.out.println("Emise par : " + auth.getName() + " " + auth.getAuthorities());
            System.out.println("===========================");
            notificationService.saveBroadcast(message, auth.getName());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private AbstractAuthenticationToken authenticate(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            log.warn("Message RabbitMQ rejete : aucun jeton dans l'en-tete Authorization");
            throw new AmqpRejectAndDontRequeueException("Jeton absent");
        }
        try {
            Jwt jwt = jwtDecoder.decode(authorization.substring("Bearer ".length()));
            return authenticationConverter.convert(jwt);
        } catch (JwtException e) {
            log.warn("Message RabbitMQ rejete : jeton invalide ({})", e.getMessage());
            throw new AmqpRejectAndDontRequeueException("Jeton invalide", e);
        }
    }
}
