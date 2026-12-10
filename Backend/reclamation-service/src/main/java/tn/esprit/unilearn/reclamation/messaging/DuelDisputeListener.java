package tn.esprit.unilearn.reclamation.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.unilearn.reclamation.entity.*;
import tn.esprit.unilearn.reclamation.repository.ClaimRepository;

/**
 * FONCTIONNALITE ASYNCHRONE n.3 : MS5 (Node.js) -> RabbitMQ -> MS3.
 * Quand un joueur conteste un duel dans MS5, MS5 publie duel.disputed. MS3 le recoit ici,
 * sans que MS5 attende de reponse, et cree automatiquement une reclamation DUEL_DISPUTE.
 * Regles metier :
 *  - un message en double (meme duel, meme plaignant) est ignore (idempotence) ;
 *  - le gagnant du duel ne peut pas le contester ;
 *  - motif CHEATING (triche) -> priorite HIGH ;
 *  - plaignant ayant deja 2 litiges rejetes -> priorite LOW (plaintes abusives).
 */
@Component
public class DuelDisputeListener {

    private static final Logger log = LoggerFactory.getLogger(DuelDisputeListener.class);

    private final ClaimRepository repo;

    public DuelDisputeListener(ClaimRepository repo) {
        this.repo = repo;
    }

    @RabbitListener(queues = ClaimEvents.QUEUE_DUEL_DISPUTED)
    @Transactional
    public void onDuelDisputed(ClaimEvents.DuelDisputed event) {
        log.info("[RabbitMQ] recu duel.disputed : {}", event);
        String reference = "DUEL-" + event.duelId();

        if (repo.existsByStudentIdAndTypeAndReferenceId(event.complainantId(), ClaimType.DUEL_DISPUTE, reference)) {
            log.info("Litige du duel {} deja enregistre pour {} : message ignore", event.duelId(), event.complainantId());
            return;
        }
        if (event.complainantId().equals(event.winnerId())) {
            log.warn("Le gagnant {} ne peut pas contester le duel {} : message ignore", event.winnerId(), event.duelId());
            return;
        }

        ClaimPriority priority = "CHEATING".equalsIgnoreCase(event.reason()) ? ClaimPriority.HIGH : ClaimPriority.NORMAL;
        long rejectedBefore = repo.countByTypeAndStudentIdAndStatus(ClaimType.DUEL_DISPUTE, event.complainantId(), ClaimStatus.REJECTED);
        if (rejectedBefore >= 2) {
            priority = ClaimPriority.LOW;
        }

        Claim claim = new Claim();
        claim.setType(ClaimType.DUEL_DISPUTE);
        claim.setStudentId(event.complainantId());
        claim.setTargetUserId(event.opponentId());
        claim.setReferenceId(reference);
        claim.setSubject("Litige sur le duel #" + event.duelId() + " (" + event.reason() + ")");
        claim.setDescription(event.details() == null || event.details().isBlank()
                ? "Contestation du resultat du duel #" + event.duelId() : event.details());
        claim.setPriority(priority);
        claim.setAssignedTo("admin-duels");
        if (event.at() != null) {
            claim.setIncidentDate(event.at().toLocalDate());
        }
        Claim saved = repo.save(claim);
        log.info("Reclamation {} creee automatiquement pour le litige du duel {} (priorite {})",
                saved.getId(), event.duelId(), priority);
    }
}
