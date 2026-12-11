package com.unilearn.quiz.exception;

/** Le cours existe mais il est fermé (available = false) : 409 Conflict. */
public class CourseUnavailableException extends RuntimeException {
    public CourseUnavailableException(String message) {
        super(message);
    }
}
