package com.unilearn.ms1.courses.api;

import com.unilearn.ms1.courses.service.ConflictException;
import com.unilearn.ms1.courses.service.ForbiddenOperationException;
import com.unilearn.ms1.courses.service.ResourceNotFoundException;
import feign.FeignException;
import feign.codec.DecodeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail handleNotFound(ResourceNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Resource not found", exception.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException exception) {
        return problem(HttpStatus.CONFLICT, "Request conflict", exception.getMessage());
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    ProblemDetail handleForbidden(ForbiddenOperationException exception) {
        return problem(HttpStatus.FORBIDDEN, "Operation forbidden", exception.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataConflict(DataIntegrityViolationException exception) {
        return problem(
                HttpStatus.CONFLICT,
                "Data conflict",
                "The operation conflicts with existing related data."
        );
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

    /** Remote service stopped, absent from Eureka, too slow or in error (RetryableException is a FeignException). */
    @ExceptionHandler(FeignException.class)
    ProblemDetail handleRemoteFailure(FeignException exception) {
        log.warn("Feign call failed: {}", exception.getMessage());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Remote service unavailable",
                "A required microservice does not answer. Try again later.");
    }

    @ExceptionHandler(DecodeException.class)
    ProblemDetail handleUnreadableRemoteAnswer(DecodeException exception) {
        log.warn("Feign answer cannot be read: {}", exception.getMessage());
        return problem(HttpStatus.BAD_GATEWAY, "Invalid remote answer",
                "A microservice sent an answer that MS1 cannot read.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail handleUnreadableBody(HttpMessageNotReadableException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Malformed request", "The request body is missing or is not valid JSON.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "Invalid parameter",
                "Parameter '" + exception.getName() + "' has an invalid value."
        );
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
