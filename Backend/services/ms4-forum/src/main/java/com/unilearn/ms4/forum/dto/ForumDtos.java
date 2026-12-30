package com.unilearn.ms4.forum.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Objets recus par l'API (corps des requetes). */
public final class ForumDtos {

    private ForumDtos() {}

    /** authorId est optionnel : avec un jeton Keycloak, l'auteur est le preferred_username du jeton. */
    public record QuestionRequest(
            @NotNull Long courseId,
            String authorId,
            @NotBlank @Size(max = 200) String title,
            @NotBlank String body,
            List<String> tags) {

        public QuestionRequest withAuthorId(String author) {
            return new QuestionRequest(courseId, author, title, body, tags);
        }
    }

    public record AnswerRequest(
            String authorId,
            @NotBlank String body) {

        public AnswerRequest withAuthorId(String author) {
            return new AnswerRequest(author, body);
        }
    }

    /** userId optionnel : avec un jeton, le votant est l'utilisateur du jeton. */
    public record VoteRequest(String userId) {}
}
