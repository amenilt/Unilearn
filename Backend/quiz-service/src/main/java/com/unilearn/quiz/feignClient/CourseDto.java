package com.unilearn.quiz.feignClient;

/**
 * DTO distant : copie des cles utiles du JSON renvoye par MS1
 * (GET http://ms1-courses/api/courses/{id}). Les autres cles sont ignorees.
 * status vaut DRAFT, PUBLISHED ou ARCHIVED.
 */
public record CourseDto(Long id, String title, String description, String teacherId, String status,
                        String categoryName, String subjectName) {

    public boolean isPublished() {
        return "PUBLISHED".equalsIgnoreCase(status);
    }

    public boolean isArchived() {
        return "ARCHIVED".equalsIgnoreCase(status);
    }
}
