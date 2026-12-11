package com.unilearn.quiz.dto;

/** Option AVEC la bonne reponse : reserve aux appels internes (MS5), bloque dans la gateway. */
public record AnswerKeyOption(Long id, String text, boolean correct) {
}
