package com.unilearn.ms4.forum.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Documentation OpenAPI de MS4.
 * Le serveur "/" est relatif : depuis le Swagger de MS4 (8084) les appels vont vers 8084,
 * depuis le Swagger unifie de la Gateway (8080) ils passent par la Gateway.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI forumOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("UniLearn - MS4 Forum Q&A")
                        .description("Questions, reponses, votes et reponse acceptee")
                        .version("1.0.0"))
                .servers(List.of(new Server().url("/").description("Serveur courant (MS4 ou Gateway)")))
                // bouton "Authorize" : coller le jeton Keycloak (access_token)
                .components(new Components().addSecuritySchemes("keycloak", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("keycloak"));
    }
}
