package tn.esprit.unilearn.reclamation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.unilearn.reclamation.dto.remote.AttemptDto;
import tn.esprit.unilearn.reclamation.dto.remote.QuizDto;
import tn.esprit.unilearn.reclamation.dto.remote.StudentResultDto;

import java.util.List;

/**
 * Client OpenFeign vers MS2 Quiz (nom Eureka du service d'Ameni : MS2-QUIZ).
 * Le jeton de l'utilisateur est relaye par FeignAuthConfig : MS2 applique ses propres regles de roles.
 */
@FeignClient(name = "MS2-QUIZ")
public interface QuizClient {

    @GetMapping("/api/quizzes/{id}")
    QuizDto findById(@PathVariable("id") Long id);

    @GetMapping("/api/quizzes")
    List<QuizDto> findByCourse(@RequestParam("courseId") Long courseId);

    /** Toutes les tentatives d'un quiz. Reserve par MS2 aux roles TEACHER et ADMIN. */
    @GetMapping("/api/quizzes/{id}/results")
    List<AttemptDto> results(@PathVariable("id") Long quizId);

    /** Resultats d'UN etudiant, tous quiz confondus (ouvert a tout utilisateur connecte dans MS2). */
    @GetMapping("/api/quizzes/results")
    List<StudentResultDto> resultsOfStudent(@RequestParam("studentId") String studentId);
}
