package com.unilearn.ms2.quiz.api;

import com.unilearn.ms2.quiz.service.ConflictException;
import com.unilearn.ms2.quiz.service.ForbiddenOperationException;
import com.unilearn.ms2.quiz.service.InvalidQuizRequestException;
import com.unilearn.ms2.quiz.service.ResourceNotFoundException;
import feign.FeignException;
import feign.RetryableException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail handleNotFound(ResourceNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Resource not found", exception.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException exception) {
        return problem(HttpStatus.CONFLICT, "Quiz conflict", exception.getMessage());
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    ProblemDetail handleForbidden(ForbiddenOperationException exception) {
        return problem(HttpStatus.FORBIDDEN, "Operation forbidden", exception.getMessage());
    }

    @ExceptionHandler(InvalidQuizRequestException.class)
    ProblemDetail handleInvalidRequest(InvalidQuizRequestException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid quiz request", exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException exception) {
        Map<String, String> errors = exception.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        error -> error.getField(),
                        error -> error.getDefaultMessage() == null ? "Invalid value." : error.getDefaultMessage(),
                        (first, ignored) -> first
                ));
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Validation failed", "Request data is invalid.");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail handleConstraintViolation(ConstraintViolationException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Validation failed", "Request parameters are invalid.");
    }

    @ExceptionHandler(RetryableException.class)
    ProblemDetail handleRemoteUnavailable(RetryableException exception) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "MS1 unavailable", "Course service is unavailable.");
    }

    @ExceptionHandler(FeignException.class)
    ProblemDetail handleRemoteFailure(FeignException exception) {
        if (exception.status() == 404) {
            return problem(HttpStatus.NOT_FOUND, "Course not found", "Course was not found in MS1.");
        }
        if (exception.status() >= 500 || exception.status() < 0) {
            return problem(HttpStatus.SERVICE_UNAVAILABLE, "MS1 unavailable", "Course service could not complete the request.");
        }
        return problem(HttpStatus.BAD_GATEWAY, "MS1 request failed", "Course service returned an unexpected response.");
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
