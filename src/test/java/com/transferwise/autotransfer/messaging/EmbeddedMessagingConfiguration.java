package com.transferwise.autotransfer.messaging;

import com.transferwise.tasks.helpers.executors.ExecutorThreadFactory;
import com.transferwise.tasks.impl.tokafka.test.IToKafkaTestHelper;
import com.transferwise.tasks.impl.tokafka.test.ToKafkaTestHelper;
import com.transferwise.tasks.test.ITestTasksService;
import com.transferwise.tasks.test.TestTasksService;
import com.transferwise.test.embedded.kafka.EmbeddedKafkaProperties;
import com.transferwise.test.embedded.kafka.EmbeddedKafkaServer;
import com.transferwise.test.embedded.zookeeper.EmbeddedZookeeperProperties;
import com.transferwise.test.embedded.zookeeper.EmbeddedZookeeperServer;
import lombok.Data;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.retry.RetryForever;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Primary;

import javax.annotation.PostConstruct;

@TestConfiguration
@EnableConfigurationProperties({
		EmbeddedKafkaProperties.class,
		EmbeddedZookeeperProperties.class,
		EmbeddedMessagingConfiguration.CuratorConfig.class
})
public class EmbeddedMessagingConfiguration {
	@Autowired
	private EmbeddedKafkaProperties embeddedKafkaProperties;

	@Bean
	public EmbeddedZookeeperServer embeddedZookeeperServer() {
		return new EmbeddedZookeeperServer();
	}

	@Bean
	@DependsOn("embeddedZookeeperServer")
	public EmbeddedKafkaServer embeddedKafkaServer() {
		return new EmbeddedKafkaServer();
	}


	@Bean(destroyMethod = "close")
	@DependsOn("embeddedKafkaServer")
	@Primary
	public CuratorFramework curatorFramework(@Autowired CuratorConfig config) {
		CuratorFramework curatorFramework = CuratorFrameworkFactory.builder()
				.connectionTimeoutMs(config.connectionTimeoutMs)
				.sessionTimeoutMs(config.sessionTimeoutMs)
				.canBeReadOnly(false)
				.connectString(embeddedKafkaProperties.getZookeeperConnectString())
				.retryPolicy(new RetryForever(config.retryTimeoutMs))
				.threadFactory(new ExecutorThreadFactory("statements-curator"))
				.build();

		curatorFramework.start();
		return curatorFramework;
	}

	@Bean
	@Primary
	@DependsOn("curatorFramework")
	public ITestTasksService testTasksService() {
		return new TestTasksService();
	}

	@Bean
	@Primary
	public IToKafkaTestHelper toKafkaTestHelper() {
		return new ToKafkaTestHelper();
	}

	@Data
	@ConfigurationProperties("curator")
	static class CuratorConfig {
		private int sessionTimeoutMs;
		private int connectionTimeoutMs;
		private int retryTimeoutMs;
	}

	@PostConstruct
	public void setupKafkaAndZookeeperConnectionString() {
		System.setProperty("spring.kafka.bootstrap-servers", "localhost:" + embeddedKafkaProperties.getPort());
		System.setProperty("zookeeper.connect-string", embeddedKafkaProperties.getZookeeperConnectString());
	}
}
