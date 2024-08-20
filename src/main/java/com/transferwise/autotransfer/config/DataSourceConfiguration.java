package com.transferwise.autotransfer.config;

import com.zaxxer.hikari.HikariDataSource;
import lombok.RequiredArgsConstructor;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.flyway.FlywayDataSource;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationInitializer;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;

@Configuration
@RequiredArgsConstructor
public class DataSourceConfiguration {

	@Primary
	@Bean(name = "postgresDataSource")
    @DependsOn("mariaFlywayInitializer")
	public DataSource postgresDataSource(
			@Value("${postgres.datasource.url}") String url,
			@Value("${postgres.datasource.username}") String user,
			@Value("${postgres.datasource.password}") String password,
			@Value("${postgres.datasource.hikari.pool-name}") String poolName,
			@Value("${postgres.datasource.hikari.maximum-pool-size}") int poolSize,
			@Value("${postgres.datasource.hikari.connection-timeout}") long connectionTimeout,
			@Value("${postgres.datasource.hikari.minimum-idle}") int mininmumIdle) {

		HikariDataSource hds = new HikariDataSource();
		hds.setJdbcUrl(url);
		hds.setUsername(user);
		hds.setPassword(password);
		hds.setPoolName(poolName);
		hds.setMaximumPoolSize(poolSize);
		hds.setConnectionTimeout(connectionTimeout);
		hds.setMinimumIdle(mininmumIdle);
		return hds;
	}

	@Bean(name = "postgresFlywayDataSource")
	@FlywayDataSource
	public HikariDataSource postgresFlywayDataSource(
			@Value("${postgres.flyway.url}") String url,
			@Value("${postgres.flyway.username}") String user,
			@Value("${postgres.flyway.password}") String password,
			@Value("${postgres.flyway.hikari.pool-name}") String poolName,
            @Value("${postgres.flyway.hikari.maximum-pool-size}") int poolSize,
            @Value("${postgres.flyway.hikari.minimum-idle}") int mininmumIdle) {

		final HikariDataSource hds = new HikariDataSource();
		hds.setJdbcUrl(url);
		hds.setUsername(user);
		hds.setPassword(password);
		hds.setPoolName(poolName);
		hds.setMaximumPoolSize(poolSize); // Keeping it 2 because the new version of Flyway uses 2 active connections for Postgres
		hds.setMinimumIdle(mininmumIdle);
		return hds;
	}

	@Bean(name = "postgresFlyway")
	public Flyway postgresFlyway(
			@Qualifier("postgresFlywayDataSource") DataSource postgresFlywayDataSource,
			@Value("${postgres.flyway.location}") String location,
			@Value("${postgres.flyway.table}") String table,
			@Value("${postgres.flyway.baseline-on-migrate}") Boolean baselineOnMigrate,
			@Value("${postgres.flyway.mixed}") Boolean isMixed) {

		return Flyway.configure()
		             .dataSource(postgresFlywayDataSource)
		             .locations(location)
		             .table(table)
		             .baselineOnMigrate(baselineOnMigrate)
		             .mixed(isMixed)
		             .load();
	}

	@Bean
	public FlywayMigrationInitializer mariaFlywayInitializer(@Qualifier("postgresFlyway") Flyway mariaFlyway) {
		return new FlywayMigrationInitializer(mariaFlyway, flywayMigrationStrategy());
	}

	@Bean
	public FlywayMigrationStrategy flywayMigrationStrategy() {
		return Flyway::migrate;
	}
}
