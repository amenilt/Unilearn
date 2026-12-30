package com.unilearn.quiz.dto;

/** Resume d'un quiz pour un etudiant : alreadyTaken = il a deja une tentative. */
public record QuizSummary(Long id, String title, int duration, int questionCount, int maxScore, boolean alreadyTaken) {
}
