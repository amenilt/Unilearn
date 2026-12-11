package com.unilearn.quiz.exception;

/** Regle metier violee par l'etat actuel des donnees : 409 Conflict. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
