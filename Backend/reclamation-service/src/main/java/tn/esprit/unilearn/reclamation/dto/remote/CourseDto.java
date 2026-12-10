package tn.esprit.unilearn.reclamation.dto.remote;

/**
 * DTO distant : reprend exactement les cles du JSON renvoye par MS1-COURS pour GET /api/courses/{id}.
 * { "id":1, "title":"...", "description":"...", "teacherId":"ens-010", "available":true, "servedBy":"8081" }
 */
public record CourseDto(Long id, String title, String description, String teacherId,
                        boolean available, String servedBy) {
}
