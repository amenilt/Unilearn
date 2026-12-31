package com.unilearn.quiz.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

/**
 * Documentation OpenAPI de MS2 (http://.../v3/api-docs, Swagger UI /swagger-ui.html).
 * Declare le schema de securite "bearerAuth" (jeton JWT Keycloak) et l'applique a tous les endpoints :
 * Swagger affiche le bouton "Authorize" et envoie "Authorization: Bearer <jeton>".
 * Le serveur "/" garde des URL relatives : via la Gateway, les appels "Try it out" passent par la Gateway.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "UniLearn - MS2 Quiz", version = "1.0",
                description = "Quiz, tentatives, contestations de note et rapports. Securise par Keycloak "
                        + "(realm unilearn) : STUDENT passe et conteste, TEACHER cree et consulte, ADMIN supprime."),
        servers = @Server(url = "/"),
        security = @SecurityRequirement(name = "bearerAuth"))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT",
        in = SecuritySchemeIn.HEADER,
        description = "Jeton d'acces Keycloak : POST /realms/unilearn/protocol/openid-connect/token")
public class OpenApiConfig {
}
