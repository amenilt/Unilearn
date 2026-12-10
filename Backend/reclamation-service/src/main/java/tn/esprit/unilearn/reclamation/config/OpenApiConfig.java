package tn.esprit.unilearn.reclamation.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Documentation OpenAPI / Swagger de MS3.
 * Swagger UI direct     : http://localhost:8083/swagger-ui.html
 * Via la Gateway        : http://localhost:8090/swagger-ui.html (choisir "MS3 Reclamations")
 * JSON OpenAPI          : http://localhost:8083/v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI ms3OpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("UniLearn - MS3 Reclamations")
                        .version("1.0.0")
                        .description("Depot et suivi des reclamations des etudiants. "
                                + "Statuts : OPEN -> IN_PROGRESS -> RESOLVED (ou REJECTED). "
                                + "Une transition interdite renvoie 409.")
                        .contact(new Contact().name("Mohamed Rhouma")))
                // URL relative : "Try it out" appelle la meme origine que la page Swagger.
                // Depuis le portail de la Gateway (8090), les requetes passent donc par la Gateway.
                .servers(List.of(new Server().url("/").description("Serveur courant (Gateway ou instance)")));
    }
}
