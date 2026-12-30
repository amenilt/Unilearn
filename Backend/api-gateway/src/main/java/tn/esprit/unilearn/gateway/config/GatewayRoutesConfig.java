package tn.esprit.unilearn.gateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * METHODE 1 : routes declarees dans une classe de configuration (RouteLocator).
 *
 * Route = id + predicate (Path) + URI de destination (+ filtres eventuels).
 */
@Configuration
public class GatewayRoutesConfig {

    /**
     * Partie 2 - Configuration STATIQUE : la Gateway pointe directement sur l'adresse du
     * microservice (http://localhost:port), sans passer par Eureka.
     * Activee avec le profil "static" : --spring.profiles.active=static
     */
    @Bean
    @Profile("static")
    public RouteLocator staticRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("RECLAMATIONS-STATIC", r -> r.path("/api/claims/**")
                        .uri("http://localhost:8083"))
                .route("DUELS-STATIC", r -> r.path("/api/duels/**", "/api/badges/**", "/api/leaderboard/**")
                        .uri("http://localhost:8085"))
                .build();
    }

    /**
     * Partie 3 - Configuration DYNAMIQUE : "lb://nom-eureka". La Gateway demande a Eureka
     * la liste des instances UP du service, puis Spring Cloud LoadBalancer en choisit une.
     * (Ici pour MS5 ; MS3 est configure par la methode 2 dans application.properties.)
     */
    @Bean
    @Profile("!static")
    public RouteLocator dynamicRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("DUELS", r -> r.path("/api/duels/**", "/api/badges/**", "/api/leaderboard/**",
                                "/api/notifications/**", "/api/players/**")
                        .uri("lb://ms5-duels"))
                // fournisseurs utilises par MS3 et par le front
                .route("COURS", r -> r.path("/api/courses/**").uri("lb://ms1-cours"))
                .route("ETUDIANTS", r -> r.path("/api/students/**").uri("lb://ms-etudiants"))
                // documentation OpenAPI de MS5, exposee sous /duels/v3/api-docs
                .route("DUELS-DOCS", r -> r.path("/duels/v3/api-docs")
                        .filters(f -> f.rewritePath("/duels/(?<rest>.*)", "/${rest}"))
                        .uri("lb://ms5-duels"))
                .build();
    }
}
