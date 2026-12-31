package com.unilearn.quiz.exception;

import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ResourceNotFoundException exception, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiError> handleForbidden(ForbiddenException exception, HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, exception.getMessage(), request);
    }

    @ExceptionHandler({DuplicateAttemptException.class, CourseUnavailableException.class, ConflictException.class})
    public ResponseEntity<ApiError> handleConflict(RuntimeException exception, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    // ---- Erreurs de la communication distante (OpenFeign) ----

    /** Ressource introuvable chez le service distant : 404 Not Found. */
    @ExceptionHandler(FeignException.NotFound.class)
    public ResponseEntity<ApiError> handleRemoteNotFound(FeignException.NotFound exception, HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, "Ressource introuvable dans le service distant", request);
    }

    /** Le service distant (MS1) exige un jeton Keycloak valide : 401 relaye. */
    @ExceptionHandler(FeignException.Unauthorized.class)
    public ResponseEntity<ApiError> handleRemoteUnauthorized(FeignException.Unauthorized exception,
                                                             HttpServletRequest request) {
        return error(HttpStatus.UNAUTHORIZED,
                "Le service distant exige un jeton Keycloak (en-tete Authorization: Bearer ...)", request);
    }

    /** Jeton valide mais role insuffisant chez le service distant : 403 relaye. */
    @ExceptionHandler(FeignException.Forbidden.class)
    public ResponseEntity<ApiError> handleRemoteForbidden(FeignException.Forbidden exception,
                                                          HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, "Acces refuse par le service distant (role insuffisant)", request);
    }

    /** Réponse JSON illisible pour le DTO : 502 Bad Gateway. */
    @ExceptionHandler(DecodeException.class)
    public ResponseEntity<ApiError> handleDecode(DecodeException exception, HttpServletRequest request) {
        return error(HttpStatus.BAD_GATEWAY, "Réponse illisible du service distant : " + exception.getMessage(), request);
    }

    /** Le service distant refuse l'operation (regle metier, doublon) : 409 relaye, ce n'est pas une panne. */
    @ExceptionHandler(FeignException.Conflict.class)
    public ResponseEntity<ApiError> handleRemoteConflict(FeignException.Conflict exception, HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, "Operation refusee par " + remoteService(exception), request);
    }

    /** Service arrêté, injoignable ou absent d'Eureka : 503 Service Unavailable. */
    @ExceptionHandler({RetryableException.class, FeignException.class})
    public ResponseEntity<ApiError> handleServiceUnavailable(FeignException exception, HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, remoteService(exception) + " indisponible : " + exception.getMessage(),
                request);
    }

    /** Nom du service appele, lu dans l'URL Feign (http://ms3-reclamations/api/claims -> MS3-RECLAMATIONS). */
    static String remoteService(FeignException exception) {
        try {
            String host = java.net.URI.create(exception.request().url()).getHost();
            return host == null ? "Le service distant" : host.toUpperCase(java.util.Locale.ROOT);
        } catch (RuntimeException unreadable) {
            return "Le service distant";
        }
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, IllegalArgumentException.class,
            MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> handleBadRequest(Exception exception, HttpServletRequest request) {
        String message = exception instanceof MethodArgumentNotValidException validationException
                ? validationException.getBindingResult().getFieldErrors().stream()
                    .map(error -> error.getField() + ": " + error.getDefaultMessage())
                    .collect(Collectors.joining("; "))
                : exception.getMessage();
        return error(HttpStatus.BAD_REQUEST, message, request);
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String message, HttpServletRequest request) {
        ApiError body = new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message,
                request.getRequestURI());
        return ResponseEntity.status(status).body(body);
    }
}
