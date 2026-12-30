package tn.esprit.unilearn.cours;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * VERSION DE TEST de MS1 (en attendant le vrai MS1 d'Ayoub) : inscriptions de l'utilisateur connecte.
 * GET /api/enrollments/me est appele par MS2 Quiz (Feign, jeton relaye) pour "les quiz de mes cours".
 * Regle de test : chaque etudiant est inscrit a tous les cours ouverts.
 * L'identifiant vient du jeton (claim preferred_username). Le jeton n'est PAS verifie ici :
 * la Gateway l'a deja valide (ce service de test n'est pas securise).
 */
@RestController
public class EnrollmentController {

    private static final Pattern USERNAME = Pattern.compile("\"preferred_username\"\\s*:\\s*\"([^\"]+)\"");

    private final CourseRepository repo;

    public EnrollmentController(CourseRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/api/enrollments/me")
    public List<Map<String, Object>> myEnrollments(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        String studentId = usernameOf(authorization);
        return repo.findAll().stream()
                .filter(Course::isAvailable)
                .map(c -> Map.<String, Object>of(
                        "id", c.getId(), "courseId", c.getId(), "courseTitle", c.getTitle(), "studentId", studentId))
                .toList();
    }

    private static String usernameOf(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) return "anonyme";
        String[] parts = authorization.substring(7).split("\\.");
        if (parts.length < 2) return "anonyme";
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        Matcher m = USERNAME.matcher(payload);
        return m.find() ? m.group(1) : "anonyme";
    }
}
