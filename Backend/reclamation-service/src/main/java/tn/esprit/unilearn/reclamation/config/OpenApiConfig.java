package tn.esprit.unilearn.reclamation.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Documentation OpenAPI / Swagger de MS3.
 * Via la Gateway : http://localhost:8090/swagger-ui.html (choisir "MS3 Reclamations")
 * Direct         : http://localhost:8083/swagger-ui.html
 *
 * Securite : schema "bearerAuth" (jeton JWT Keycloak) applique a toute l'API.
 * Dans Swagger : bouton "Authorize" -> coller le jeton -> tous les "Try it out" l'envoient.
 */
@Configuration
public class OpenApiConfig {

    static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI ms3OpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("UniLearn - MS3 Reclamations")
                        .version("1.0.0")
                        .description("""
                                Depot et suivi des reclamations des etudiants (cours, notes de quiz, forum, duels).
                                Statuts : OPEN -> IN_PROGRESS -> RESOLVED (ou REJECTED) ; une transition interdite renvoie 409.

                                **Securite (Keycloak)** : toutes les routes exigent un jeton JWT.
                                1. Obtenir un jeton : `POST http://localhost:8180/realms/unilearn/protocol/openid-connect/token`
                                   avec `grant_type=password`, `client_id=unilearn-front`, `username=etu-001`, `password=password`
                                   (enseignant : `ens-010` / `password`, admin : `admin` / `admin`).
                                2. Cliquer sur **Authorize** et coller la valeur de `access_token`.

                                Roles : STUDENT (deposer, consulter), TEACHER (changer le statut, dossier etudiant), ADMIN (supprimer).
                                Sans jeton : 401 ; role insuffisant : 403.""")
                        .contact(new Contact().name("Mohamed Rhouma").email("mohamed.rhouma@esprit.tn")))
                // URL relative : depuis le portail de la Gateway (8090), "Try it out" passe par la Gateway
                .servers(List.of(new Server().url("/").description("Serveur courant (Gateway ou instance)")))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Jeton d'acces emis par Keycloak (realm unilearn)"))
                        .addSchemas("ErrorResponse", new ObjectSchema()
                                .description("Corps de toutes les reponses d'erreur (GlobalExceptionHandler)")
                                .addProperty("timestamp", new StringSchema().example("2026-12-30T18:00:00"))
                                .addProperty("status", new IntegerSchema().example(409))
                                .addProperty("error", new StringSchema().example("Conflict"))
                                .addProperty("message", new StringSchema()
                                        .example("L'etudiant etu-001 a deja une reclamation sur le cours 2"))))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    /**
     * Pour chaque code d'erreur (4xx / 5xx) documente, Swagger affiche le schema ErrorResponse
     * (et non plus l'objet Claim), et on ajoute 401 / 403 qui peuvent arriver partout.
     */
    @Bean
    OpenApiCustomizer errorResponses() {
        return openApi -> openApi.getPaths().values().forEach(path -> path.readOperations().forEach(op -> {
            var responses = op.getResponses();
            responses.addApiResponse("401", new io.swagger.v3.oas.models.responses.ApiResponse()
                    .description("Jeton absent ou invalide"));
            responses.addApiResponse("403", new io.swagger.v3.oas.models.responses.ApiResponse()
                    .description("Role insuffisant"));
            responses.forEach((code, response) -> {
                if (code.startsWith("4") || code.startsWith("5")) {
                    response.setContent(new Content().addMediaType("application/json",
                            new MediaType().schema(new Schema<>().$ref("#/components/schemas/ErrorResponse"))));
                }
            });
        }));
    }
}
