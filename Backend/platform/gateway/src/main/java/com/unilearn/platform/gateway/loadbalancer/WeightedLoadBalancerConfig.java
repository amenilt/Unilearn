package com.unilearn.platform.gateway.loadbalancer;

import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * Algorithme Weighted (round robin pondere) : une instance de poids 3 recoit
 * environ 3 fois plus de requetes qu'une instance de poids 1.
 *
 * Le poids est lu dans les metadonnees Eureka de l'instance (cle "weight"),
 * par exemple : --eureka.instance.metadata-map.weight=3
 * Sans metadonnee, le poids vaut 1.
 *
 * Applique uniquement au service ms3-reclamations (voir LoadBalancerConfig).
 */
public class WeightedLoadBalancerConfig {

    @Bean
    public ServiceInstanceListSupplier weightedServiceInstanceListSupplier(ConfigurableApplicationContext context) {
        return ServiceInstanceListSupplier.builder()
                .withDiscoveryClient()
                .withWeighted()
                .build(context);
    }
}
