package tn.esprit.unilearn.reclamation.exception;

import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/** Transforme les exceptions en reponses JSON propres avec le bon code HTTP. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> handleApi(ApiException e) {
        return body(e.getStatus(), e.getMessage());
    }

    // ===== Atelier 3 : erreurs de la communication distante (OpenFeign) =====

    /** Le service distant repond 404 : candidat/etudiant ou cours introuvable. */
    @ExceptionHandler(FeignException.NotFound.class)
    public ResponseEntity<Map<String, Object>> handleRemoteNotFound(FeignException.NotFound e) {
        return body(HttpStatus.NOT_FOUND, "Ressource distante introuvable : " + e.request().url());
    }

    /** La reponse JSON du service distant ne peut pas etre convertie en DTO. */
    @ExceptionHandler(DecodeException.class)
    public ResponseEntity<Map<String, Object>> handleDecode(DecodeException e) {
        log.error("Reponse distante illisible : {}", e.getMessage());
        return body(HttpStatus.BAD_GATEWAY, "Reponse du service distant illisible (JSON incompatible avec le DTO)");
    }

    /** Service arrete : connexion refusee ou delai depasse. */
    @ExceptionHandler(RetryableException.class)
    public ResponseEntity<Map<String, Object>> handleRetryable(RetryableException e) {
        log.warn("Service distant injoignable : {}", e.getMessage());
        return body(HttpStatus.SERVICE_UNAVAILABLE, "Service distant injoignable (arrete ou trop lent) : " + e.getMessage());
    }

    /** Toute autre erreur Feign, dont "aucune instance dans Eureka" (503 renvoye par le LoadBalancer). */
    @ExceptionHandler(FeignException.class)
    public ResponseEntity<Map<String, Object>> handleFeign(FeignException e) {
        log.warn("Erreur d'appel distant (HTTP {}) : {}", e.status(), e.getMessage());
        return body(HttpStatus.SERVICE_UNAVAILABLE, "Service distant indisponible : " + e.getMessage());
    }

    /** Filet de securite pour la regle 4 : la contrainte d'unicite (student_id, course_id). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDuplicate(DataIntegrityViolationException e) {
        return body(HttpStatus.CONFLICT, "Cet etudiant a deja une reclamation sur ce cours");
    }

    // ===== erreurs de saisie =====

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException e) {
        String details = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " : " + f.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return body(HttpStatus.BAD_REQUEST, details);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException e) {
        return body(HttpStatus.BAD_REQUEST,
                "Corps JSON invalide (date au format AAAA-MM-JJ, statut : OPEN, IN_PROGRESS, RESOLVED ou REJECTED)");
    }

    private ResponseEntity<Map<String, Object>> body(HttpStatus status, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("timestamp", LocalDateTime.now().toString());
        m.put("status", status.value());
        m.put("error", status.getReasonPhrase());
        m.put("message", message);
        return ResponseEntity.status(status).body(m);
    }
}
