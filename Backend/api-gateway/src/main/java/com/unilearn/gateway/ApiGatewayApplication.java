package com.unilearn.gateway;

import com.unilearn.loadbalancer.CoursPriorityLoadBalancerConfiguration;
import com.unilearn.loadbalancer.QuizRandomLoadBalancerConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;

@SpringBootApplication
@EnableDiscoveryClient
@LoadBalancerClients({
        @LoadBalancerClient(name = "QUIZ-SERVICE", configuration = QuizRandomLoadBalancerConfiguration.class),
        @LoadBalancerClient(name = "COURS-SERVICE", configuration = CoursPriorityLoadBalancerConfiguration.class)
})
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
