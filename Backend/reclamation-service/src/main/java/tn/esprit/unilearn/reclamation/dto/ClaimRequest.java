package tn.esprit.unilearn.reclamation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Corps de POST /api/claims. Un champ obligatoire manquant => 400.
 * incidentDate : date du probleme (facultative, date du jour par defaut, jamais dans le futur).
 */
public record ClaimRequest(
        @NotBlank String studentId,
        @NotNull Long courseId,
        @NotBlank @Size(max = 150) String subject,
        @NotBlank @Size(max = 2000) String description,
        LocalDate incidentDate) {
}
