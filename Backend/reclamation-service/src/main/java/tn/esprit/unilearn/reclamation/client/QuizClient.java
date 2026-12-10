package tn.esprit.unilearn.reclamation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.unilearn.reclamation.dto.remote.AttemptDto;
import tn.esprit.unilearn.reclamation.dto.remote.QuizDto;

import java.util.List;

/** Client OpenFeign vers MS2 Quiz (nom Eureka du service d'Ameni : QUIZ-SERVICE). */
@FeignClient(name = "QUIZ-SERVICE")
public interface QuizClient {

    @GetMapping("/api/quizzes/{id}")
    QuizDto findById(@PathVariable("id") Long id);

    @GetMapping("/api/quizzes")
    List<QuizDto> findByCourse(@RequestParam("courseId") Long courseId);

    /** Toutes les tentatives d'un quiz (la plus recente en premier). */
    @GetMapping("/api/quizzes/{id}/results")
    List<AttemptDto> results(@PathVariable("id") Long quizId);
}
