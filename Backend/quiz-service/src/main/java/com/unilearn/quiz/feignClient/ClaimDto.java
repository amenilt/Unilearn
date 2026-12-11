package com.unilearn.quiz.feignClient;

/** DTO distant : une reclamation de MS3. status vaut OPEN, IN_PROGRESS, RESOLVED ou REJECTED. */
public record ClaimDto(Long id, String studentId, Long courseId, String subject, String status) {

    public boolean isPending() {
        return "OPEN".equalsIgnoreCase(status) || "IN_PROGRESS".equalsIgnoreCase(status);
    }
}
