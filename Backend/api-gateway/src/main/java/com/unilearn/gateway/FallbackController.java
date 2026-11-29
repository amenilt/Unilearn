package com.unilearn.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class FallbackController {

    @RequestMapping("/fallback/quiz")
    public ResponseEntity<Map<String, String>> quizUnavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of(
                        "service", "quiz-service",
                        "error", "SERVICE_UNAVAILABLE",
                        "message", "Le service Quiz est temporairement indisponible."
                ));
    }
}
