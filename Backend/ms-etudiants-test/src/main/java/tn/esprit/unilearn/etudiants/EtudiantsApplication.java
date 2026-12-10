package tn.esprit.unilearn.etudiants;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Annuaire des etudiants - FOURNISSEUR de test pour l'atelier OpenFeign.
 * Dans UniLearn, les etudiants vivent dans Keycloak (identifiants etu-001, etu-002...) ;
 * ce petit service joue ce role pour que MS3 puisse verifier qu'un etudiant existe.
 * Nom Eureka : MS-ETUDIANTS.
 */
@SpringBootApplication
@EnableDiscoveryClient
public class EtudiantsApplication {
    public static void main(String[] args) {
        SpringApplication.run(EtudiantsApplication.class, args);
    }
}
