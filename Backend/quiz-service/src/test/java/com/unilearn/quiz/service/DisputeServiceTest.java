package com.unilearn.quiz.service;

import com.unilearn.quiz.dto.DisputeRequest;
import com.unilearn.quiz.entity.Attempt;
import com.unilearn.quiz.entity.DisputeStatus;
import com.unilearn.quiz.entity.Quiz;
import com.unilearn.quiz.entity.ScoreDispute;
import com.unilearn.quiz.exception.ConflictException;
import com.unilearn.quiz.exception.ForbiddenException;
import com.unilearn.quiz.feignClient.ClaimCreateRequest;
import com.unilearn.quiz.feignClient.ClaimDto;
import com.unilearn.quiz.feignClient.CoursClient;
import com.unilearn.quiz.feignClient.ReclamationClient;
import com.unilearn.quiz.messaging.ClaimResolvedEvent;
import com.unilearn.quiz.repository.AttemptRepository;
import com.unilearn.quiz.repository.ScoreDisputeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DisputeServiceTest {
    private static final ZoneId ZONE = ZoneId.of("Africa/Tunis");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZONE);

    @Mock
    private AttemptRepository attemptRepository;
    @Mock
    private ScoreDisputeRepository disputeRepository;
    @Mock
    private CoursClient coursClient;
    @Mock
    private ReclamationClient reclamationClient;
    private DisputeService service;

    @BeforeEach
    void setUp() {
        service = new DisputeService(attemptRepository, disputeRepository, coursClient, reclamationClient, CLOCK);
    }

    @Test
    void createCallsMs1ThenCreatesClaimInMs3() {
        when(attemptRepository.findById(5L)).thenReturn(Optional.of(attempt(2)));
        when(disputeRepository.existsByAttemptId(5L)).thenReturn(false);
        when(coursClient.findById(1L)).thenReturn(QuizServiceTest.course(1L, "PUBLISHED"));
        when(reclamationClient.create(any())).thenReturn(new ClaimDto(101L, "etu-001", 1L, "s", "OPEN"));
        when(disputeRepository.save(any(ScoreDispute.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(5L, new DisputeRequest("etu-001", "La question 2 avait deux bonnes reponses"));

        ArgumentCaptor<ClaimCreateRequest> claim = ArgumentCaptor.forClass(ClaimCreateRequest.class);
        verify(reclamationClient).create(claim.capture());
        assertEquals(1L, claim.getValue().courseId());
        assertTrue(claim.getValue().subject().startsWith("Contestation de note"));
        assertEquals(101L, response.claimId());
        assertEquals(DisputeStatus.OPEN, response.status());
    }

    @Test
    void ms3ConflictBecomes409NotUnavailable() {
        when(attemptRepository.findById(5L)).thenReturn(Optional.of(attempt(2)));
        when(disputeRepository.existsByAttemptId(5L)).thenReturn(false);
        when(coursClient.findById(1L)).thenReturn(QuizServiceTest.course(1L, "PUBLISHED"));
        feign.Request feignRequest = feign.Request.create(feign.Request.HttpMethod.POST,
                "http://ms3-reclamations/api/claims", java.util.Map.of(), null, null, null);
        when(reclamationClient.create(any())).thenThrow(new feign.FeignException.Conflict(
                "reclamation COURSE deja ouverte", feignRequest, null, java.util.Map.of()));

        ConflictException conflict = assertThrows(ConflictException.class,
                () -> service.create(5L, new DisputeRequest("etu-001", "La question 2 etait ambigue")));
        assertTrue(conflict.getMessage().contains("MS3"));
        verify(disputeRepository, never()).save(any());
    }

    @Test
    void onlyTheAuthorCanDispute() {
        when(attemptRepository.findById(5L)).thenReturn(Optional.of(attempt(2)));
        assertThrows(ForbiddenException.class,
                () -> service.create(5L, new DisputeRequest("etu-999", "Je conteste cette note svp")));
        verifyNoInteractions(reclamationClient);
    }

    @Test
    void disputeAfterSevenDaysIsRefused() {
        when(attemptRepository.findById(5L)).thenReturn(Optional.of(attempt(8)));
        when(disputeRepository.existsByAttemptId(5L)).thenReturn(false);
        assertThrows(ConflictException.class,
                () -> service.create(5L, new DisputeRequest("etu-001", "Je conteste cette note svp")));
        verifyNoInteractions(coursClient, reclamationClient);
    }

    @Test
    void acceptedClaimCancelsTheAttemptOnlyOnce() {
        ScoreDispute dispute = new ScoreDispute();
        dispute.setId(1L);
        dispute.setAttemptId(5L);
        dispute.setClaimId(101L);
        dispute.setStatus(DisputeStatus.OPEN);
        Attempt attempt = attempt(2);
        when(disputeRepository.findByClaimId(101L)).thenReturn(Optional.of(dispute));
        when(attemptRepository.findById(5L)).thenReturn(Optional.of(attempt));

        service.applyClaimDecision(new ClaimResolvedEvent(101L, "RESOLVED", "ok", Instant.now()));
        assertEquals(DisputeStatus.ACCEPTED, dispute.getStatus());
        verify(attemptRepository).delete(attempt);

        // meme evenement recu une 2e fois : ignore (idempotence)
        String second = service.applyClaimDecision(new ClaimResolvedEvent(101L, "RESOLVED", "ok", Instant.now()));
        assertTrue(second.startsWith("ignore"));
    }

    @Test
    void claimThatIsNotADisputeIsIgnored() {
        when(disputeRepository.findByClaimId(7L)).thenReturn(Optional.empty());
        assertTrue(service.applyClaimDecision(new ClaimResolvedEvent(7L, "RESOLVED", null, null)).startsWith("ignore"));
        verify(attemptRepository, never()).delete(any());
    }

    private Attempt attempt(int daysAgo) {
        Quiz quiz = QuizServiceTest.sampleQuiz();
        Attempt attempt = new Attempt();
        attempt.setId(5L);
        attempt.setStudentId("etu-001");
        attempt.setScore(2);
        attempt.setDate(LocalDateTime.now(CLOCK).minusDays(daysAgo));
        attempt.setQuiz(quiz);
        return attempt;
    }
}
