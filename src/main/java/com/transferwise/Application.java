package com.transferwise;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.EnableEurekaClient;

@SpringBootApplication
@EnableEurekaClient
@Slf4j
public class Application {

public static void main(String[] args) {
		try {
			SpringApplication springApplication = new SpringApplication(Application.class);
			springApplication.run(args);
		} catch (Exception e) {
			log.error("Shutting down because of exception.", e);
		}
	}
}

