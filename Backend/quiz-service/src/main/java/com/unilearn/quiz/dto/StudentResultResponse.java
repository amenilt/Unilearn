package com.unilearn.quiz.dto;

import java.time.LocalDateTime;

/** Resultat d'un etudiant a un quiz (consomme par MS5 pour le profil joueur). */
public record StudentResultResponse(Long attemptId, Long quizId, String quizTitle, Long courseId,
                                    int score, int maxScore, boolean passed, LocalDateTime date) {
}
