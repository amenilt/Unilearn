package tn.esprit.unilearn.reclamation.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Corps de PUT /api/claims/{id} : on ne modifie que le texte ou la date (champs facultatifs). */
public record ClaimUpdateRequest(
        @Size(max = 150) String subject,
        @Size(max = 2000) String description,
        LocalDate incidentDate) {
}
