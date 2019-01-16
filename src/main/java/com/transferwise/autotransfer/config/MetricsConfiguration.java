package com.transferwise.autotransfer.config;

import io.micrometer.core.aop.TimedAspect;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.prometheus.PrometheusMeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.autoconfigure.metrics.MeterRegistryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.net.InetAddress;
import java.net.UnknownHostException;

@Configuration
@Profile("!integration")
public class MetricsConfiguration {

	@Bean
	public MeterRegistryCustomizer<PrometheusMeterRegistry> prometheusMeterRegistryCustomizer(
			@Value("${spring.application.name}") String applicationName
	) {
		return registry -> {
			registry.config().commonTags("appnode", hostName(applicationName));
			registry.config().commonTags("app", applicationName);
		};
	}

	@Bean
	public TimedAspect timedAspect(MeterRegistry registry) {
		return new TimedAspect(registry);
	}

	private String hostName(String applicationName) {
		try {
			return InetAddress.getLocalHost().getHostName();
		} catch (UnknownHostException e) {
			return applicationName;
		}
	}
}
