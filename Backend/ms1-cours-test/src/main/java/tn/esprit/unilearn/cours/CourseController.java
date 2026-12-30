package tn.esprit.unilearn.cours;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** API fournisseur : GET un cours par id, liste, et ouverture / fermeture d'un cours. */
@RestController
@RequestMapping("/api/courses")
public class CourseController {

    private static final Logger log = LoggerFactory.getLogger(CourseController.class);

    private final CourseRepository repo;

    @Value("${server.port}")
    private String port;

    public CourseController(CourseRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public List<Course> findAll() {
        return repo.findAll().stream().map(this::served).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Course> findById(@PathVariable Long id) {
        log.info("GET /api/courses/{} servi par l'instance {}", id, port);
        return repo.findById(id).map(c -> ResponseEntity.ok(served(c))).orElse(ResponseEntity.notFound().build());
    }

    /** Fermer / ouvrir un cours (equivalent de PATCH /api/jobs/{id}/availability de l'atelier). */
    @PatchMapping("/{id}/availability")
    public ResponseEntity<Course> setAvailability(@PathVariable Long id, @RequestParam boolean available) {
        return repo.findById(id).map(c -> {
            c.setAvailable(available);
            return ResponseEntity.ok(served(repo.save(c)));
        }).orElse(ResponseEntity.notFound().build());
    }

    private Course served(Course c) {
        c.setServedBy(port);
        return c;
    }
}
