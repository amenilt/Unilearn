package com.unilearn.quiz.controller;

import com.unilearn.quiz.dto.DisputeRequest;
import com.unilearn.quiz.dto.DisputeResponse;
import com.unilearn.quiz.service.DisputeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class DisputeController {
    private final DisputeService disputeService;

    public DisputeController(DisputeService disputeService) {
        this.disputeService = disputeService;
    }

    /**
     * Fonction synchrone n°3 (MS2 -> MS1 + MS3) : contester la note d'une tentative.
     * 201 cree | 403 pas l'auteur | 404 tentative ou cours | 409 deja contestee, delai depasse, cours archive
     * | 503 MS1 ou MS3 indisponible.
     */
    @PostMapping("/api/attempts/{attemptId}/disputes")
    @ResponseStatus(HttpStatus.CREATED)
    public DisputeResponse create(@PathVariable Long attemptId, @Valid @RequestBody DisputeRequest request) {
        return disputeService.create(attemptId, request);
    }

    /** Contestations d'un etudiant, avec leur statut (OPEN, ACCEPTED, REJECTED). */
    @GetMapping("/api/disputes")
    public List<DisputeResponse> findByStudent(@RequestParam String studentId) {
        return disputeService.findByStudent(studentId);
    }
}
