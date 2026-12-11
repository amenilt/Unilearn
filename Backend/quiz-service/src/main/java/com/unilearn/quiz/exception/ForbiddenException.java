package com.unilearn.quiz.exception;

/** L'utilisateur n'a pas le droit d'agir sur cette ressource : 403 Forbidden. */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
