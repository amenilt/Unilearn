package com.unilearn.quiz.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilearn.quiz.service.DisputeService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.SimpleMessageConverter;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** MS2 applique la decision de MS3 a partir de claim.status.changed (message tel que MS3 le publie). */
class ClaimEventsListenerTest {

    private final DisputeService disputeService = mock(DisputeService.class);
    private final ClaimEventsListener listener =
            new ClaimEventsListener(disputeService, new EventPayloadReader(new ObjectMapper()));

    private static Message ms3Message(String newStatus) {
        String json = "{\"claimId\":101,\"type\":\"COURSE\",\"studentId\":\"etu-001\",\"targetUserId\":null,"
                + "\"referenceId\":null,\"courseId\":1,\"oldStatus\":\"IN_PROGRESS\",\"newStatus\":\"" + newStatus
                + "\",\"at\":[2026,12,31,12,0,0]}";
        // en-tetes reels d'un message de MS3 (RabbitTemplate + Jackson2JsonMessageConverter cote MS3)
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setHeader("__TypeId__", "tn.esprit.unilearn.reclamation.messaging.ClaimEvents$ClaimStatusChanged");
        return new Message(json.getBytes(StandardCharsets.UTF_8), properties);
    }

    @Test
    void ms3TypeIdHeaderIsNotRejectedByTheListenerConverter() {
        // la fabrique des @RabbitListener de MS2 utilise SimpleMessageConverter (RabbitJwtPropagation) :
        // la classe __TypeId__ de MS3, inconnue de MS2, n'est jamais chargee ; le JSON reste brut
        Message message = ms3Message("RESOLVED");

        Object payload = new SimpleMessageConverter().fromMessage(message);

        assertArrayEquals(message.getBody(), (byte[]) payload);
    }

    @Test
    void claimNotLinkedToADisputeIsIgnoredWithoutError() {
        org.mockito.Mockito.when(disputeService.applyClaimDecision(any()))
                .thenReturn("ignore (pas une contestation de note)");

        listener.onClaimStatusChanged(ms3Message("REJECTED"));

        verify(disputeService).applyClaimDecision(any());
    }

    @Test
    void resolvedStatusIsAppliedAsFinalDecision() {
        listener.onClaimStatusChanged(ms3Message("RESOLVED"));

        ArgumentCaptor<ClaimResolvedEvent> decision = ArgumentCaptor.forClass(ClaimResolvedEvent.class);
        verify(disputeService).applyClaimDecision(decision.capture());
        assertEquals(101L, decision.getValue().claimId());
        assertEquals("RESOLVED", decision.getValue().status());
    }

    @Test
    void nonFinalStatusIsIgnored() {
        listener.onClaimStatusChanged(ms3Message("IN_PROGRESS"));

        verify(disputeService, never()).applyClaimDecision(any());
    }
}
