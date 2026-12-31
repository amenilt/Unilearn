package com.unilearn.ms2.quiz.api;

import com.unilearn.ms2.quiz.api.dto.CourseQuizInsightResponse;
import com.unilearn.ms2.quiz.api.dto.CreateQuizRequest;
import com.unilearn.ms2.quiz.api.dto.QuizAttemptResponse;
import com.unilearn.ms2.quiz.api.dto.QuizResponse;
import com.unilearn.ms2.quiz.api.dto.QuizSummaryResponse;
import com.unilearn.ms2.quiz.api.dto.SubmitQuizRequest;
import com.unilearn.ms2.quiz.service.QuizService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@Validated
@RequestMapping("/api/quizzes")
public class QuizController {

    private final QuizService quizService;

    public QuizController(QuizService quizService) {
        this.quizService = quizService;
    }

    @GetMapping
    public List<QuizSummaryResponse> findAll(
            @RequestParam(required = false) @Positive Long courseId,
            @RequestHeader("Authorization") String authorization,
            Authentication authentication
    ) {
        return quizService.findAll(
                courseId,
                subjectId(authentication),
                isStaff(authentication),
                authorization
        );
    }

    @GetMapping("/insights/me")
    @PreAuthorize("hasAnyRole('STUDENT', 'ADMIN')")
    public List<CourseQuizInsightResponse> myInsights(
            @RequestParam(required = false) @Positive Long courseId,
            Authentication authentication
    ) {
        return quizService.insightsForStudent(subjectId(authentication), courseId);
    }

    @GetMapping("/{id}")
    public QuizResponse findById(@PathVariable @Positive Long id, Authentication authentication) {
        return quizService.findById(id, isStaff(authentication));
    }

    @PostMapping
    public ResponseEntity<QuizResponse> create(
            @Valid @RequestBody CreateQuizRequest request,
            @RequestHeader("Authorization") String authorization,
            Authentication authentication
    ) {
        QuizResponse created = quizService.create(request, subjectId(authentication), authorization);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/{id}/publish")
    public QuizResponse publish(@PathVariable @Positive Long id, Authentication authentication) {
        return quizService.publish(id, subjectId(authentication), hasRole(authentication, "ADMIN"));
    }

    @PostMapping("/{id}/submit")
    public ResponseEntity<QuizAttemptResponse> submit(
            @PathVariable @Positive Long id,
            @Valid @RequestBody SubmitQuizRequest request,
            @RequestHeader("Authorization") String authorization,
            Authentication authentication
    ) {
        return ResponseEntity.status(201)
                .body(quizService.submit(id, subjectId(authentication), authorization, request));
    }

    @GetMapping("/{id}/results")
    public List<QuizAttemptResponse> results(@PathVariable @Positive Long id, Authentication authentication) {
        return quizService.results(id, subjectId(authentication), hasRole(authentication, "ADMIN"));
    }

    private static String subjectId(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
            return jwtAuthentication.getToken().getSubject();
        }
        return authentication.getName();
    }

    private static boolean isStaff(Authentication authentication) {
        return hasRole(authentication, "TEACHER") || hasRole(authentication, "ADMIN");
    }

    private static boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority -> authority.equals("ROLE_" + role));
    }
}
