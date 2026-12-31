package com.unilearn.ms2.quiz.service;

public class InvalidQuizRequestException extends RuntimeException {

    public InvalidQuizRequestException(String message) {
        super(message);
    }
}
