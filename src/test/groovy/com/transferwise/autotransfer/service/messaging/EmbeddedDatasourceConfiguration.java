package com.transferwise.autotransfer.service.messaging;

import com.transferwise.test.embedded.postgres.EmbeddedPostgresProperties;
import com.transferwise.test.embedded.postgres.EmbeddedPostgresServer;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.core.type.AnnotatedTypeMetadata;

import javax.sql.DataSource;

@TestConfiguration
@Conditional({EmbeddedDatasourceConfiguration.OnlyForTestWhenNotInCircleCi.class})
@EnableConfigurationProperties(EmbeddedPostgresProperties.class)
public class EmbeddedDatasourceConfiguration {
	@Autowired
	private EmbeddedPostgresProperties embeddedPostgresProperties;

	@Bean
	public EmbeddedPostgresServer embeddedPostgresServer() {
		return new EmbeddedPostgresServer();
	}

	@Primary
	@Bean
	@DependsOn("embeddedPostgresServer")
	public DataSource testDataSource() {
		return DataSourceBuilder.create()
				.username(embeddedPostgresProperties.getUsername())
				.password(embeddedPostgresProperties.getPassword())
				.url(getUrl(embeddedPostgresProperties))
				.build();
	}

	@Primary
	@Bean
	@DependsOn("embeddedPostgresServer")
	public Flyway flyway() {
		Flyway flyway = new Flyway();

		flyway.setDataSource(testDataSource());
		flyway.setBaselineOnMigrate(true);

		flyway.repair();
		flyway.migrate();
		return flyway;
	}

	private String getUrl(EmbeddedPostgresProperties properties) {
		return "jdbc:postgresql://localhost:" + properties.getPort() + "/" + properties.getDatabaseName();
	}

	static class OnlyForTestWhenNotInCircleCi implements Condition {
		@Override
		public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
			return context.getEnvironment().acceptsProfiles("test")
					&& !context.getEnvironment().acceptsProfiles("circleci");
		}
	}
}
