package tn.esprit.unilearn.reclamation.dto.remote;

import java.util.List;

/**
 * DTO distant : GET /api/quizzes/{id} de MS2 Quiz (quiz-service d'Ameni).
 * Les options (et donc les bonnes reponses) sont volontairement ignorees : MS3 n'en a pas besoin.
 */
public record QuizDto(Long id, Long courseId, String title, int duration, List<Question> questions) {

    public record Question(Long id, String text, int points) {}

    /** Note maximale du quiz = somme des points des questions. */
    public int maxScore() {
        return questions == null ? 0 : questions.stream().mapToInt(Question::points).sum();
    }
}
