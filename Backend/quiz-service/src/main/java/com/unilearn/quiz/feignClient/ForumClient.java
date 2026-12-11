package com.unilearn.quiz.feignClient;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** Client OpenFeign vers MS4 Forum Q&A (Akrem). */
@FeignClient(name = "ms4-forum")
public interface ForumClient {

    @GetMapping("/api/questions")
    List<ForumQuestionDto> findByCourse(@RequestParam("course") Long courseId);
}
