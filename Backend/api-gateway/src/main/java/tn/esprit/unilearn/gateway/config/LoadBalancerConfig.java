package tn.esprit.unilearn.gateway.config;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;

/**
 * Partie 3 - Question 3 : strategie de load balancing PAR SERVICE.
 *
 * Par defaut, Spring Cloud LoadBalancer utilise RoundRobinLoadBalancer (tourniquet) pour
 * tous les services. Ici on applique RandomLoadBalancer UNIQUEMENT au service
 * "ms3-reclamations" (equivalent du service "candidat" de l'enonce). MS5 reste en Round Robin.
 *
 * Desactivable pour revenir au comportement par defaut : --unilearn.lb.random=false
 */
@Configuration
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "unilearn.lb.random", havingValue = "true", matchIfMissing = true)
@LoadBalancerClient(name = "ms3-reclamations", configuration = Ms3RandomLoadBalancerConfig.class)
public class LoadBalancerConfig {
}
