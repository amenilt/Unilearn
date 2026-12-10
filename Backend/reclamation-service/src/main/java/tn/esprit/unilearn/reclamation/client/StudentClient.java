package tn.esprit.unilearn.reclamation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.unilearn.reclamation.dto.remote.StudentDto;

/**
 * Client OpenFeign vers l'annuaire des etudiants (equivalent de CandidatClient dans l'atelier).
 * Aucune URL ni aucun port : seulement le nom Eureka MS-ETUDIANTS.
 */
@FeignClient(name = "MS-ETUDIANTS")
public interface StudentClient {

    @GetMapping("/api/students/{id}")
    StudentDto findById(@PathVariable("id") String id);
}
