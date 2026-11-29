package com.unilearn.loadbalancer;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.Response;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CoursPriorityLoadBalancerConfigurationTest {

    @Test
    void choosesTheLowestPriorityNumber() {
        ServiceInstance lowerPriority = instance("cours-service:8083", 8083, "2");
        ServiceInstance preferred = instance("cours-service:8081", 8081, "1");

        Response<ServiceInstance> response =
                CoursPriorityLoadBalancerConfiguration.chooseByPriority(
                        List.of(lowerPriority, preferred)
                );

        assertThat(response.getServer()).isSameAs(preferred);
    }

    @Test
    void choosesTheLowestPortWhenPrioritiesAreEqual() {
        ServiceInstance laterPort = instance("cours-service:8083", 8083, "1");
        ServiceInstance earlierPort = instance("cours-service:8081", 8081, "1");

        Response<ServiceInstance> response =
                CoursPriorityLoadBalancerConfiguration.chooseByPriority(
                        List.of(laterPort, earlierPort)
                );

        assertThat(response.getServer()).isSameAs(earlierPort);
    }

    @Test
    void returnsNoInstanceWhenTheRegistryIsEmpty() {
        Response<ServiceInstance> response =
                CoursPriorityLoadBalancerConfiguration.chooseByPriority(List.of());

        assertThat(response.hasServer()).isFalse();
    }

    private ServiceInstance instance(String instanceId, int port, String priority) {
        return new DefaultServiceInstance(
                instanceId,
                "COURS-SERVICE",
                "localhost",
                port,
                false,
                Map.of("priority", priority)
        );
    }
}
