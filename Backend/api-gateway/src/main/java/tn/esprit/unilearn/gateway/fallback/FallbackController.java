package tn.esprit.unilearn.gateway.fallback;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Bonus - Circuit Breaker : reponse de repli renvoyee par la Gateway quand MS3 est
 * indisponible (ou quand le circuit "reclamationsCB" est OPEN).
 */
@RestController
public class FallbackController {

    @RequestMapping("/fallback/reclamations")
    public Mono<ResponseEntity<Map<String, Object>>> reclamationsFallback() {
        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "message", "Service Reclamations temporairement indisponible, reessayez plus tard",
                "degraded", true,
                "timestamp", LocalDateTime.now().toString())));
    }
}
