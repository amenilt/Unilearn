package tn.esprit.unilearn.reclamation.messaging;

import java.time.LocalDateTime;

/**
 * Messages echanges par RabbitMQ (format JSON).
 * Exchange "unilearn.events" (type topic) :
 *   MS3 publie  claim.status.changed  et  claim.escalated   -> consommes par MS5
 *   MS5 publie  duel.disputed                                -> consomme par MS3
 */
public final class ClaimEvents {

    private ClaimEvents() {}

    public static final String EXCHANGE = "unilearn.events";
    public static final String RK_STATUS_CHANGED = "claim.status.changed";
    public static final String RK_ESCALATED = "claim.escalated";
    public static final String RK_DUEL_DISPUTED = "duel.disputed";
    public static final String QUEUE_DUEL_DISPUTED = "ms3.duel-disputed";

    /** Publie quand un enseignant / admin change le statut d'une reclamation. */
    public record ClaimStatusChanged(Long claimId, String type, String studentId, String targetUserId,
                                     String referenceId, Long courseId, String oldStatus, String newStatus,
                                     LocalDateTime at) {}

    /** Publie quand une reclamation reste OPEN trop longtemps (escalade automatique). */
    public record ClaimEscalated(Long claimId, String type, String studentId, String assignedTo,
                                 String priority, long openSinceMinutes, LocalDateTime at) {}

    /** Recu de MS5 : un joueur conteste le resultat d'un duel. */
    public record DuelDisputed(Long duelId, Long quizId, String complainantId, String opponentId,
                               String winnerId, String reason, String details, LocalDateTime at) {}
}
