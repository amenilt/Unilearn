package com.unilearn.ms1.courses.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** name = Eureka name of the service: no URL and no port in the code. */
@FeignClient(name = "ms-etudiants")
public interface StudentClient {

    @GetMapping("/api/students/{id}")
    StudentDto findById(@PathVariable("id") String id);
}
