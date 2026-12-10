package tn.esprit.unilearn.reclamation.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.unilearn.reclamation.entity.Claim;
import tn.esprit.unilearn.reclamation.entity.ClaimComment;
import tn.esprit.unilearn.reclamation.entity.ClaimPriority;
import tn.esprit.unilearn.reclamation.entity.ClaimStatus;
import tn.esprit.unilearn.reclamation.repository.ClaimRepository;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * FONCTIONNALITE ASYNCHRONE n.2 : escalade automatique (delai de traitement / SLA).
 * Toutes les 30 s, MS3 cherche les reclamations restees OPEN trop longtemps (personne ne les a prises) :
 *  - priorite HIGH ou URGENT : delai divise par 2 (plus urgent) ;
 *  - la reclamation passe en URGENT, recoit un commentaire systeme ;
 *  - MS3 publie claim.escalated sur RabbitMQ -> MS5 previent l'etudiant et le responsable.
 * Delai de demo : 2 minutes (en production on mettrait 48 h : unilearn.escalation.open-max-age=PT48H).
 */
@Component
public class EscalationScheduler {

    private static final Logger log = LoggerFactory.getLogger(EscalationScheduler.class);

    private final ClaimRepository repo;
    private final ApplicationEventPublisher events;

    @Value("${unilearn.escalation.open-max-age:PT2M}")
    private Duration maxAge;

    public EscalationScheduler(ClaimRepository repo, ApplicationEventPublisher events) {
        this.repo = repo;
        this.events = events;
    }

    @Scheduled(fixedDelayString = "${unilearn.escalation.check-every:PT30S}", initialDelayString = "PT20S")
    @Transactional
    public void escalateForgottenClaims() {
        LocalDateTime now = LocalDateTime.now();
        // on charge celles qui depassent le delai le plus court, puis on applique le delai de chacune
        for (Claim c : repo.findByStatusAndEscalatedFalseAndCreatedAtBefore(ClaimStatus.OPEN, now.minus(maxAge.dividedBy(2)))) {
            Duration limit = c.getPriority().ordinal() >= ClaimPriority.HIGH.ordinal() ? maxAge.dividedBy(2) : maxAge;
            if (c.getCreatedAt().isAfter(now.minus(limit))) {
                continue;
            }
            long minutes = Duration.between(c.getCreatedAt(), now).toMinutes();
            c.setEscalated(true);
            c.setEscalatedAt(now);
            c.setPriority(ClaimPriority.URGENT);
            c.addComment(new ClaimComment("systeme",
                    "Escalade automatique : reclamation non prise en charge depuis " + minutes + " min."));
            log.warn("Escalade de la reclamation {} (OPEN depuis {} min)", c.getId(), minutes);
            events.publishEvent(new ClaimEvents.ClaimEscalated(c.getId(), c.getType().name(), c.getStudentId(),
                    c.getAssignedTo(), c.getPriority().name(), minutes, now));
        }
    }
}
