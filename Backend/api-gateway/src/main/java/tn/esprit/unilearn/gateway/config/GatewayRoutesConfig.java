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
                // ---- Places reservees pour l'equipe (voir GUIDE-INTEGRATION.md) ----
                // Tant que le service n'est pas inscrit dans Eureka, la route repond 503.
                // MS2 Quiz (Ameni) : nom Eureka ms2-quiz
                // quizzes + contestations de note (POST /api/attempts/{id}/disputes, GET /api/disputes)
                .route("QUIZ", r -> r.path("/api/quizzes/**", "/api/attempts/**", "/api/disputes/**")
                        .uri("lb://ms2-quiz"))
                // MS4 Forum (Akrem) : nom Eureka ms4-forum.
                // Le front appelle /api/forum/questions/... ; la Gateway retire "forum" avant
                // d'envoyer a MS4 (/api/questions/...). Ainsi "questions" du forum ne se melange
                // jamais avec les questions de quiz, et le code de MS4 ne change pas.
                // /api/questions et /api/answers (chemins reels de MS4) sont aussi routes : c'est ce
                // qu'utilise le bouton "Try it out" de la documentation Swagger de MS4.
                .route("FORUM", r -> r.path("/api/forum/questions/**", "/api/forum/answers/**",
                                "/api/questions/**", "/api/answers/**")
                        .filters(f -> f.rewritePath("/api/forum/(?<rest>.*)", "/api/${rest}"))
                        .uri("lb://ms4-forum"))
                // documentations OpenAPI de MS2 et MS4 pour le portail Swagger unifie.
                // PreserveHostHeader : springdoc annonce alors http://localhost:8090 comme serveur,
                // donc "Try it out" passe par la Gateway (avec le jeton).
                .route("QUIZ-DOCS", r -> r.path("/quiz/v3/api-docs")
                        .filters(f -> f.rewritePath("/quiz/(?<rest>.*)", "/${rest}").preserveHostHeader())
                        .uri("lb://ms2-quiz"))
                .route("FORUM-DOCS", r -> r.path("/forum/v3/api-docs")
                        .filters(f -> f.rewritePath("/forum/(?<rest>.*)", "/${rest}").preserveHostHeader())
                        .uri("lb://ms4-forum"))
                // MS6 AI (Med Aziz, Python FastAPI) : nom Eureka MS6-AI.
                // /api/ai/v1/... -> /api/v1/... ; /api/ai/health -> /health (memes routes que sa Gateway).
                // Sa doc Swagger "vue Gateway" est servie par MS6 lui-meme : /api/ai/v1/openapi.json
                .route("MS6-AI", r -> r.path("/api/ai/v1/**")
                        .filters(f -> f.rewritePath("/api/ai/(?<segment>v1/.*)", "/api/${segment}"))
                        .uri("lb://ms6-ai"))
                .route("MS6-AI-HEALTH", r -> r.path("/api/ai/health", "/api/ai/health/ready")
                        .filters(f -> f.rewritePath("/api/ai/(?<segment>health.*)", "/${segment}"))
                        .uri("lb://ms6-ai"))
                // documentation OpenAPI de MS5, exposee sous /duels/v3/api-docs
                .route("DUELS-DOCS", r -> r.path("/duels/v3/api-docs")
                        .filters(f -> f.rewritePath("/duels/(?<rest>.*)", "/${rest}"))
                        .uri("lb://ms5-duels"))
                .build();
    }
}
