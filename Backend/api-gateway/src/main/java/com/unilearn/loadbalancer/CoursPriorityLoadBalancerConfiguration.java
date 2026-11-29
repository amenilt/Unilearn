package com.unilearn.loadbalancer;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultResponse;
import org.springframework.cloud.client.loadbalancer.EmptyResponse;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.Response;
import org.springframework.cloud.loadbalancer.core.ReactorServiceInstanceLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import reactor.core.publisher.Mono;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class CoursPriorityLoadBalancerConfiguration {

    @Bean
    ReactorServiceInstanceLoadBalancer coursPriorityLoadBalancer(
            Environment environment,
            LoadBalancerClientFactory clientFactory) {
        String serviceId = environment.getProperty(LoadBalancerClientFactory.PROPERTY_NAME);
        ObjectProvider<ServiceInstanceListSupplier> supplier =
                clientFactory.getLazyProvider(serviceId, ServiceInstanceListSupplier.class);

        return new CoursPriorityLoadBalancer(supplier);
    }

    static Response<ServiceInstance> chooseByPriority(List<ServiceInstance> instances) {
        return instances.stream()
                .min(Comparator.comparingInt(CoursPriorityLoadBalancerConfiguration::priority)
                        .thenComparing(ServiceInstance::getHost)
                        .thenComparingInt(ServiceInstance::getPort))
                .<Response<ServiceInstance>>map(DefaultResponse::new)
                .orElseGet(EmptyResponse::new);
    }

    private static int priority(ServiceInstance instance) {
        Map<String, String> metadata = instance.getMetadata();
        String value = metadata.getOrDefault("priority", "100");
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "Invalid Eureka metadata priority '" + value + "' for " + instance.getServiceId()
                            + " instance " + instance.getHost() + ":" + instance.getPort(),
                    exception
            );
        }
    }

    private static final class CoursPriorityLoadBalancer implements ReactorServiceInstanceLoadBalancer {
        private final ObjectProvider<ServiceInstanceListSupplier> supplier;

        private CoursPriorityLoadBalancer(ObjectProvider<ServiceInstanceListSupplier> supplier) {
            this.supplier = supplier;
        }

        @Override
        public Mono<Response<ServiceInstance>> choose(Request request) {
            ServiceInstanceListSupplier instanceSupplier = supplier.getIfAvailable();
            if (instanceSupplier == null) {
                return Mono.just(new EmptyResponse());
            }

            return instanceSupplier.get(request)
                    .next()
                    .map(CoursPriorityLoadBalancerConfiguration::chooseByPriority)
                    .defaultIfEmpty(new EmptyResponse());
        }
    }
}
