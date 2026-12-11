package com.unilearn.quiz.feignClient;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/** Client OpenFeign vers MS3 Reclamations (Mohamed). */
@FeignClient(name = "ms3-reclamations")
public interface ReclamationClient {

    @PostMapping("/api/claims")
    ClaimDto create(@RequestBody ClaimCreateRequest request);

    @GetMapping("/api/claims")
    List<ClaimDto> findAll();
}
