package com.unilearn.ms4.forum.exception;

import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail handleNotFound(ResourceNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Resource not found", exception.getMessage());
    }

    @ExceptionHandler(BadRequestException.class)
    ProblemDetail handleBadRequest(BadRequestException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Bad request", exception.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException exception) {
        return problem(HttpStatus.CONFLICT, "Request conflict", exception.getMessage());
    }

    // ===== Erreurs des appels OpenFeign vers notification-service (Chapitre 6) =====

    /** Le service distant a refuse le jeton (401) ou les droits (403). */
    @ExceptionHandler({FeignException.Unauthorized.class, FeignException.Forbidden.class})
    ProblemDetail handleRemoteSecurity(FeignException exception) {
        HttpStatus status = HttpStatus.valueOf(exception.status());
        return problem(status, status.getReasonPhrase(),
                "notification-service a refuse l'acces (status " + exception.status() + ").");
    }

    /** Le service distant a repondu 404. */
    @ExceptionHandler(FeignException.NotFound.class)
    ProblemDetail handleRemoteNotFound(FeignException.NotFound exception) {
        return problem(HttpStatus.NOT_FOUND, "Remote resource not found",
                "Ressource introuvable dans notification-service.");
    }

    /** Service arrete / injoignable (connexion refusee, timeout) ou absent d'Eureka. */
    @ExceptionHandler(RetryableException.class)
    ProblemDetail handleRemoteUnavailable(RetryableException exception) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable",
                "notification-service est indisponible.");
    }

    /** Reponse distante illisible (JSON incompatible avec le DTO). */
    @ExceptionHandler(DecodeException.class)
    ProblemDetail handleRemoteDecode(DecodeException exception) {
        return problem(HttpStatus.BAD_GATEWAY, "Bad gateway",
                "Reponse invalide recue de notification-service.");
    }

    /** Autres erreurs Feign (503 "Load balancer does not contain an instance", 5xx...). */
    @ExceptionHandler(FeignException.class)
    ProblemDetail handleRemoteError(FeignException exception) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable",
                "Erreur lors de l'appel a notification-service (status " + exception.status() + ").");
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

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
