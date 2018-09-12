package com.transferwise.autotransfer.client.config;

import lombok.Data;
import org.flywaydb.core.Flyway;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@Configuration
@EnableConfigurationProperties(FlywayConfiguration.DatasourceProperties.class)
public class FlywayConfiguration {

	private static final String location = "db.migrations";
	private static final String table = "schema_version";

	@Bean
	public Flyway flyway(DatasourceProperties properties) {
		Flyway flyway = new Flyway();
		DriverManagerDataSource dataSource = getSimpleDatasource(properties);

		flyway.setDataSource(dataSource);
		flyway.setTable(table);
		flyway.setBaselineOnMigrate(true);

		flyway.setLocations(location);

		flyway.repair();
		flyway.migrate();
		return flyway;
	}

	private DriverManagerDataSource getSimpleDatasource(DatasourceProperties properties) {
		return new DriverManagerDataSource(properties.url, properties.username, properties.password);
	}

	@Data
	@ConfigurationProperties(prefix = "flyway.datasource")
	public static class DatasourceProperties {
		private String url;
		private String username;
		private String password;
	}
}
