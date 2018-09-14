package com.transferwise.autotransfer.config;

import com.transferwise.balance.api.client.FeignBalanceClient;
import com.transferwise.test.embedded.EmbeddedConfiguration;
import com.transferwise.test.embedded.mysql.EmbeddedMySqlServer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import spock.mock.DetachedMockFactory;

import javax.sql.DataSource;


@org.springframework.boot.test.context.TestConfiguration
@Import(EmbeddedConfiguration.class)
public class TestConfiguration {

	@Autowired(required = false)
	EmbeddedMySqlServer embeddedMySqlServer;

	private DetachedMockFactory factory = new DetachedMockFactory();

	@Bean
	@Profile({"test"})
	@ConfigurationProperties(prefix = "spring.datasource")
	public DataSource dataSource() {
		return DataSourceBuilder.create().build();
	}


	@Primary
	@Bean
	@Profile({"test", "provided"})
	public FeignBalanceClient feignBalanceClient() {
		return factory.Mock(FeignBalanceClient.class);
	}
}
