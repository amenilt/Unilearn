package com.unilearn.ms1.courses;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient // optional with recent Spring Cloud versions: shows that MS1 is an Eureka client
public class Ms1CoursesApplication {

    public static void main(String[] args) {
        SpringApplication.run(Ms1CoursesApplication.class, args);
    }
}
