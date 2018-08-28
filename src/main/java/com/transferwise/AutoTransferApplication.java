package com.transferwise;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.EnableEurekaClient;

@SpringBootApplication
@EnableEurekaClient
public class AutoTransferApplication {

public static void main(String[] args) {
		SpringApplication springApplication = new SpringApplication(AutoTransferApplication.class);
		springApplication.run(args);
	}
}

