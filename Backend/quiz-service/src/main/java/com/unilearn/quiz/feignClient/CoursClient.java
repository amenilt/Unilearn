package com.unilearn.quiz.feignClient;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * Client OpenFeign vers MS1 Cours (Ayoub). name = nom Eureka, aucune URL ni port en dur.
 * MS1 exige un jeton Keycloak : FeignConfig relaie l'en-tete Authorization de la requete entrante.
 */
@FeignClient(name = "ms1-courses")
public interface CoursClient {

    @GetMapping("/api/courses/{id}")
    CourseDto findById(@PathVariable("id") Long id);

    /** Inscriptions de l'etudiant identifie par le jeton. */
    @GetMapping("/api/enrollments/me")
    List<EnrollmentDto> findMyEnrollments();
}
