package com.unilearn.loadbalancer;

import org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory;
import org.springframework.cloud.loadbalancer.core.RandomLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ReactorServiceInstanceLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

public class QuizRandomLoadBalancerConfiguration {

    @Bean
    ReactorServiceInstanceLoadBalancer quizRandomLoadBalancer(
            Environment environment,
            LoadBalancerClientFactory clientFactory) {
        String serviceId = environment.getProperty(LoadBalancerClientFactory.PROPERTY_NAME);
        ObjectProvider<ServiceInstanceListSupplier> supplier =
                clientFactory.getLazyProvider(serviceId, ServiceInstanceListSupplier.class);
        return new RandomLoadBalancer(supplier, serviceId);
    }
}
