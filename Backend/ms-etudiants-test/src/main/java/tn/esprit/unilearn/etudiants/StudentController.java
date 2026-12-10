package tn.esprit.unilearn.etudiants;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collection;
import java.util.Map;

/** API fournisseur : GET un etudiant par son identifiant (ex. etu-001). */
@RestController
@RequestMapping("/api/students")
public class StudentController {

    private final Map<String, Student> students = Map.of(
            "etu-001", new Student("etu-001", "Mohamed", "Rhouma", "mohamed.rhouma@esprit.tn",
                    new Student.Address("Avenue Habib Bourguiba", "Tunis", "1001")),
            "etu-002", new Student("etu-002", "Ameni", "Ltaifi", "ameni.ltaifi@esprit.tn",
                    new Student.Address("Rue de Marseille", "Ariana", "2080")),
            "etu-003", new Student("etu-003", "Akrem", "Jouini", "akrem.jouini@esprit.tn",
                    new Student.Address("Avenue de la Liberte", "Ben Arous", "2013")));

    @GetMapping
    public Collection<Student> findAll() {
        return students.values();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Student> findById(@PathVariable String id) {
        Student s = students.get(id);
        return s == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(s);
    }
}
