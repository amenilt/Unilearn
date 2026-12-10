package tn.esprit.unilearn.reclamation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * MS3 - Reclamations (UniLearn).
 * Responsable : Mohamed Rhouma.
 *
 * Atelier 3 : MS3 est le CONSOMMATEUR. Il appelle MS-ETUDIANTS et MS1-COURS
 * avec OpenFeign, en les retrouvant par leur nom dans Eureka (aucune URL en dur).
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients // active les interfaces annotees @FeignClient (package client)
@EnableScheduling   // escalade automatique des reclamations oubliees (EscalationScheduler)
public class ReclamationApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReclamationApplication.class, args);
    }
}
