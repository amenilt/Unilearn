package com.unilearn.quiz.controller;

import com.unilearn.quiz.dto.QuizReportResponse;
import com.unilearn.quiz.service.QuizReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class QuizReportController {
    private final QuizReportService reportService;

    public QuizReportController(QuizReportService reportService) {
        this.reportService = reportService;
    }

    /** Fonction synchrone n°4 (MS2 -> MS1 + MS3 + MS4) : rapport d'un quiz pour l'enseignant. */
    @GetMapping("/api/quizzes/{id}/report")
    public QuizReportResponse report(@PathVariable Long id) {
        return reportService.report(id);
    }
}
