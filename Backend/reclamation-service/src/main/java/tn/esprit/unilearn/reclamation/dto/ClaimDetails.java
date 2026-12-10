package tn.esprit.unilearn.reclamation.dto;

import tn.esprit.unilearn.reclamation.dto.remote.CourseDto;
import tn.esprit.unilearn.reclamation.dto.remote.StudentDto;
import tn.esprit.unilearn.reclamation.entity.Claim;

/** Reponse de GET /api/claims/{id} : la reclamation enrichie par 2 appels Feign. */
public record ClaimDetails(Claim claim, StudentDto student, CourseDto course) {
}
