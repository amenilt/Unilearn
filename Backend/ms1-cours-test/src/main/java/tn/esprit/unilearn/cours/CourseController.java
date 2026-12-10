package tn.esprit.unilearn.cours;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** API fournisseur : GET un cours par id, liste, et ouverture / fermeture d'un cours. */
@RestController
@RequestMapping("/api/courses")
public class CourseController {

    private static final Logger log = LoggerFactory.getLogger(CourseController.class);

    @Value("${server.port}")
    private String port;

    // Donnees en memoire (suffisant pour un fournisseur de test)
    private final Map<Long, Course> courses = new ConcurrentHashMap<>(Map.of(
            1L, new Course(1L, "Architecture web distribuee", "Microservices, Eureka, Gateway, Feign", "ens-010", true, null),
            2L, new Course(2L, "Spring Boot avance", "JPA, securite, tests", "ens-011", true, null),
            3L, new Course(3L, "Java EE (archive)", "Ancien cours, ferme", "ens-012", false, null)));

    @GetMapping
    public List<Course> findAll() {
        return courses.values().stream().map(c -> c.servedBy(port)).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Course> findById(@PathVariable Long id) {
        log.info("GET /api/courses/{} servi par l'instance {}", id, port);
        Course c = courses.get(id);
        return c == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(c.servedBy(port));
    }

    /** Fermer / ouvrir un cours (equivalent de PATCH /api/jobs/{id}/availability de l'atelier). */
    @PatchMapping("/{id}/availability")
    public ResponseEntity<Course> setAvailability(@PathVariable Long id, @RequestParam boolean available) {
        Course c = courses.computeIfPresent(id, (k, old) -> old.withAvailable(available));
        return c == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(c.servedBy(port));
    }
}
