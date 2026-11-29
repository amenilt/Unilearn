package com.unilearn.platform.gateway.loadbalancer;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;
import org.springframework.context.annotation.Configuration;

/**
 * Strategie de load balancing choisie service par service.
 *
 * - ms4-forum        : Random   (RandomLoadBalancer)
 * - ms3-reclamations : Weighted (round robin pondere par le "weight" des instances)
 * - autres services  : Round Robin (strategie par defaut de Spring Cloud LoadBalancer)
 *
 * Les classes de configuration ne sont pas annotees @Configuration :
 * elles sont chargees uniquement dans le contexte du client concerne.
 */
@Configuration
@LoadBalancerClients({
        @LoadBalancerClient(name = "ms4-forum", configuration = RandomLoadBalancerConfig.class),
        @LoadBalancerClient(name = "ms3-reclamations", configuration = WeightedLoadBalancerConfig.class)
})
public class LoadBalancerConfig {
}
