package com.transferwise;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.system.ApplicationPidFileWriter;
import org.springframework.cloud.netflix.eureka.EnableEurekaClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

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

	@Bean
	@Profile({"production", "staging"})
	public ApplicationPidFileWriter applicationPidFileWriter() {
		return new ApplicationPidFileWriter();
	}
}

