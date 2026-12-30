package com.unilearn.quiz.feignClient;

/** Corps envoye a MS3 (POST /api/claims) : meme contrat que ClaimRequest de MS3. */
public record ClaimCreateRequest(String studentId, Long courseId, String subject, String description) {
}
