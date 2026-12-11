package com.unilearn.quiz.demo;

import com.unilearn.quiz.messaging.ClaimResolvedEvent;
import com.unilearn.quiz.messaging.CourseArchivedEvent;
import com.unilearn.quiz.messaging.MessagingNames;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * PROFIL demo UNIQUEMENT : joue le role de MS1 et MS3 en PUBLIANT de vrais messages sur RabbitMQ.
 * Le message passe par l'exchange unilearn.events puis arrive dans la file de MS2 :
 * c'est le meme chemin que si Ayoub ou Mohamed l'avaient publie.
 */
@RestController
@Profile("demo")
@RequestMapping("/demo-stubs/events")
public class DemoEventsController {
    private final RabbitTemplate rabbitTemplate;

    public DemoEventsController(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /** Simule MS1 : le cours est archive. */
    @PostMapping("/course-archived/{courseId}")
    public Map<String, Object> courseArchived(@PathVariable Long courseId) {
        rabbitTemplate.convertAndSend(MessagingNames.EXCHANGE, MessagingNames.COURSE_ARCHIVED,
                new CourseArchivedEvent(courseId, Instant.now()));
        return Map.of("published", MessagingNames.COURSE_ARCHIVED, "courseId", courseId);
    }

    /** Simule MS3 : decision sur une reclamation (status = RESOLVED ou REJECTED). */
    @PostMapping("/claim-resolved/{claimId}")
    public Map<String, Object> claimResolved(@PathVariable Long claimId,
                                             @RequestParam(defaultValue = "RESOLVED") String status) {
        rabbitTemplate.convertAndSend(MessagingNames.EXCHANGE, MessagingNames.CLAIM_RESOLVED,
                new ClaimResolvedEvent(claimId, status, "Decision de demonstration", Instant.now()));
        return Map.of("published", MessagingNames.CLAIM_RESOLVED, "claimId", claimId, "status", status);
    }
}
