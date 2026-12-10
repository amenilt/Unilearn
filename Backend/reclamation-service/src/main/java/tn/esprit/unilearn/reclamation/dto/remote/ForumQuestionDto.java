package tn.esprit.unilearn.reclamation.dto.remote;

import java.time.Instant;
import java.util.List;

/** DTO distant : une question de MS4 Forum (ms4-forum d'Akrem), avec ses reponses imbriquees. */
public record ForumQuestionDto(String id, Long courseId, String authorId, String title, String body,
                               List<String> tags, boolean solved, Instant createdAt, List<Answer> answers) {

    public record Answer(String id, String authorId, String body, int votes, boolean accepted) {}
}
