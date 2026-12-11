package com.unilearn.quiz.feignClient;

/** DTO distant : une question du forum MS4 (document MongoDB, id de type String). */
public record ForumQuestionDto(String id, Long courseId, String title, boolean solved) {
}
