package com.unilearn.ms4.forum;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients   // Chapitre 6 : active les clients OpenFeign (package client)
public class Ms4ForumApplication {

    public static void main(String[] args) {
        SpringApplication.run(Ms4ForumApplication.class, args);
    }
}
