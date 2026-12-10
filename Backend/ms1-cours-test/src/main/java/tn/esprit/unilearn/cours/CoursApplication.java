package tn.esprit.unilearn.cours;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * MS1 Cours - version simplifiee servant de FOURNISSEUR pour l'atelier OpenFeign.
 * (Le vrai MS1 est developpe par Ayoub Jleli ; ici on expose seulement ce dont MS3 a besoin.)
 * Nom Eureka : MS1-COURS.
 */
@SpringBootApplication
@EnableDiscoveryClient
public class CoursApplication {
    public static void main(String[] args) {
        SpringApplication.run(CoursApplication.class, args);
    }
}
