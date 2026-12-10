package tn.esprit.unilearn.reclamation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.unilearn.reclamation.dto.remote.CourseDto;

/**
 * Client OpenFeign vers MS1 Cours (equivalent de JobClient dans l'atelier).
 * name = nom du service dans Eureka : Feign construit http://MS1-COURS/api/courses/{id},
 * puis Spring Cloud LoadBalancer remplace MS1-COURS par l'adresse d'une instance.
 */
@FeignClient(name = "MS1-COURS")
public interface CourseClient {

    // chemin exact du controleur de MS1
    @GetMapping("/api/courses/{id}")
    CourseDto findById(@PathVariable("id") Long id);
}
