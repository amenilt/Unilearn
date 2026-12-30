package com.unilearn.ms1.courses.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Tells which MS1 instance answered: makes the load balancing of the Gateway visible. */
@RestController
@Tag(name = "Instance")
public class InstanceController {

    private final Environment environment;

    public InstanceController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/api/courses/hello")
    @Operation(summary = "Show the port of the instance that answers (public)")
    public Map<String, String> hello() {
        return Map.of(
                "service", environment.getRequiredProperty("spring.application.name"),
                "port", environment.getRequiredProperty("local.server.port")
        );
    }
}
