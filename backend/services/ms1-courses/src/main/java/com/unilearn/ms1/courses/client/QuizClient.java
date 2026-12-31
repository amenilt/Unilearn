package com.unilearn.ms1.courses.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "ms2-quiz")
public interface QuizClient {

    @GetMapping("/api/quizzes")
    List<QuizDto> findByCourse(@RequestParam("courseId") Long courseId);
}
