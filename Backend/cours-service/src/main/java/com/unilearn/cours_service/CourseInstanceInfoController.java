package com.unilearn.cours_service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/courses")
public class CourseInstanceInfoController {
    private final String applicationName;
    private final String port;
    private final String priority;

    public CourseInstanceInfoController(
            @Value("${spring.application.name:cours-service}") String applicationName,
            @Value("${server.port:8081}") String port,
            @Value("${eureka.instance.metadata-map.priority:1}") String priority) {
        this.applicationName = applicationName;
        this.port = port;
        this.priority = priority;
    }

    @GetMapping("/instance-info")
    public Map<String, String> instanceInfo() {
        return Map.of(
                "applicationName", applicationName,
                "port", port,
                "instanceId", applicationName + ":" + port,
                "priority", priority
        );
    }
}
