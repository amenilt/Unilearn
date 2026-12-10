package tn.esprit.unilearn.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Atelier 6 - API Gateway de UniLearn : point d'entree unique (port 8090).
 *
 * Les routes sont definies de deux facons (comme demande dans l'atelier) :
 *  - dans config/GatewayRoutesConfig.java (methode 1 : classe de configuration, RouteLocator)
 *  - dans application.properties          (methode 2 : fichier de proprietes)
 * Le profil "static" active les routes statiques (Partie 2), le profil par defaut
 * utilise Eureka (Partie 3, routes dynamiques lb://...).
 */
@SpringBootApplication
@EnableDiscoveryClient // Partie 1 : la Gateway s'enregistre dans Eureka et lit le registre
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
