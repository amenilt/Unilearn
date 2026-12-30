package com.unilearn.quiz.demo;

import com.unilearn.quiz.feignClient.ClaimCreateRequest;
import com.unilearn.quiz.feignClient.ClaimDto;
import com.unilearn.quiz.feignClient.CourseDto;
import com.unilearn.quiz.feignClient.EnrollmentDto;
import com.unilearn.quiz.feignClient.ForumQuestionDto;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * PROFIL demo UNIQUEMENT : imitations de MS1, MS3 et MS4 avec leurs vrais contrats d'API.
 * Les clients Feign sont rediriges ici par application-demo.yml : ce sont de vrais appels HTTP
 * Feign (visibles dans les logs), mais sans Keycloak et sans attendre les services des coequipiers.
 * Avec les vrais services, on lance MS2 SANS le profil demo : rien ici n'est charge.
 */
@RestController
@Profile("demo")
@RequestMapping("/demo-stubs")
public class DemoStubsController {

    // ---------------- MS1 Cours ----------------
    private static final Map<Long, CourseDto> COURSES = Map.of(
            1L, new CourseDto(1L, "Programmation Java", "Bases du langage", "prof-sana", "PUBLISHED", "Informatique", "Java"),
            2L, new CourseDto(2L, "Spring Boot et microservices", "Eureka, Feign, RabbitMQ", "prof-sana", "PUBLISHED", "Informatique", "Spring"),
            3L, new CourseDto(3L, "Docker (brouillon)", "En preparation", "prof-ali", "DRAFT", "DevOps", "Docker"),
            4L, new CourseDto(4L, "Ancien cours JSP", "Archive", "prof-ali", "ARCHIVED", "Informatique", "Web"));

    @GetMapping("/ms1/api/courses/{id}")
    public CourseDto course(@PathVariable Long id) {
        CourseDto course = COURSES.get(id);
        if (course == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cours " + id + " introuvable");
        }
        return course;
    }

    /** L'etudiant "connecte" de la demo, etu-001, est inscrit aux cours 1 et 2. */
    @GetMapping("/ms1/api/enrollments/me")
    public List<EnrollmentDto> myEnrollments() {
        return List.of(new EnrollmentDto(11L, 1L, "Programmation Java", "etu-001"),
                new EnrollmentDto(12L, 2L, "Spring Boot et microservices", "etu-001"));
    }

    // ---------------- MS3 Reclamations ----------------
    private final AtomicLong claimIds = new AtomicLong(100);
    private final List<ClaimDto> claims = new CopyOnWriteArrayList<>(List.of(
            new ClaimDto(1L, "etu-007", 1L, "Video du chapitre 2 illisible", "OPEN"),
            new ClaimDto(2L, "etu-009", 1L, "Exercice 4 sans correction", "IN_PROGRESS"),
            new ClaimDto(3L, "etu-002", 2L, "Probleme d'inscription", "RESOLVED")));

    @PostMapping("/ms3/api/claims")
    @ResponseStatus(HttpStatus.CREATED)
    public ClaimDto createClaim(@RequestBody ClaimCreateRequest request) {
        ClaimDto claim = new ClaimDto(claimIds.incrementAndGet(), request.studentId(), request.courseId(),
                request.subject(), "OPEN");
        claims.add(claim);
        return claim;
    }

    @GetMapping("/ms3/api/claims")
    public List<ClaimDto> claims() {
        return claims;
    }

    // ---------------- MS4 Forum ----------------
    @GetMapping("/ms4/api/questions")
    public List<ForumQuestionDto> forumQuestions(@RequestParam("course") Long courseId) {
        return List.of(
                new ForumQuestionDto("q1", 1L, "Difference entre interface et classe abstraite ?", true),
                new ForumQuestionDto("q2", 1L, "Pourquoi equals() et hashCode() ensemble ?", false),
                new ForumQuestionDto("q3", 2L, "Feign ou RestTemplate ?", false)).stream()
                .filter(question -> question.courseId().equals(courseId))
                .toList();
    }
}
