package com.unilearn.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.boot.test.mock.mockito.MockBean;

import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false"
        }
)
@AutoConfigureWebTestClient
class ApiGatewayApplicationTests {

    @Autowired
    private RouteLocator routeLocator;

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    // pas de Keycloak pendant les tests : les jetons sont simules avec mockJwt()
    @MockBean
    private ReactiveJwtDecoder jwtDecoder;

    @Test
    void requestWithoutTokenIsRejectedWith401() {
        webTestClient.get()
                .uri("/api/quizzes")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void configuresDocumentedRoutesAndOpensQuizCircuitAfterRepeatedFailures() {
        List<String> routeIds = routeLocator.getRoutes()
                .map(route -> route.getId())
                .collectList()
                .blockOptional()
                .orElseThrow();

        assertThat(routeIds).contains(
                "cours-service",
                "quiz-service",
                "cours-openapi",
                "quiz-openapi"
        );

        for (int attempt = 0; attempt < 3; attempt++) {
            webTestClient.mutateWith(mockJwt()).get()
                    .uri("/api/quizzes")
                    .exchange()
                    .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                    .expectBody()
                    .jsonPath("$.service").isEqualTo("quiz-service")
                    .jsonPath("$.error").isEqualTo("SERVICE_UNAVAILABLE");
        }

        assertThat(circuitBreakerRegistry.circuitBreaker("quizService").getState())
                .isEqualTo(CircuitBreaker.State.OPEN);

        webTestClient.mutateWith(mockJwt()).get()
                .uri("/api/quizzes")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectBody()
                .jsonPath("$.service").isEqualTo("quiz-service")
                .jsonPath("$.error").isEqualTo("SERVICE_UNAVAILABLE");
    }
}
