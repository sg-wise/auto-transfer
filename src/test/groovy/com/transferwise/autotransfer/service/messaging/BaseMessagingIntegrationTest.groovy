package com.transferwise.autotransfer.service.messaging;

import com.google.common.collect.Lists
import com.transferwise.Application
import com.transferwise.boot.gracefulshutdown.GracefulShutdownAutoConfiguration
import com.transferwise.tasks.TwTasksAutoConfiguration
import com.transferwise.tasks.helpers.kafka.KafkaProperties
import com.transferwise.tasks.impl.tokafka.test.ToKafkaTestHelper
import com.transferwise.tasks.test.ITestTasksService
import com.transferwise.test.embedded.RandomPortsInitalizer
import com.transferwise.test.utils.TestWaitUtils
import org.apache.kafka.clients.consumer.Consumer
import org.apache.kafka.clients.consumer.ConsumerRecords
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.flywaydb.core.Flyway
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

@ActiveProfiles(["test"])
@ActiveProfiles(resolver = ActiveProfilesResolver)
@SpringBootTest(
		classes = [Application, MessagingConfiguration, EmbeddedMessagingConfiguration, EmbeddedDatasourceConfiguration, TwTasksAutoConfiguration, GracefulShutdownAutoConfiguration],
		webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ContextConfiguration(initializers = RandomPortsInitalizer)
@DirtiesContext
abstract class BaseMessagingIntegrationTest extends Specification {

	@Autowired
	Flyway flyway

	@Autowired
	private KafkaProperties kafkaProperties

	def setup() {
		cleanupDatabase()
		waitForKafka()
	}

	private void cleanupDatabase() {
		flyway.clean()
		flyway.migrate()
	}

	@Autowired
	ITestTasksService taskService

	@Autowired
	ToKafkaTestHelper kafkaTestHelper

	void waitForKafka() {
		Consumer<String, String> consumer = new KafkaConsumer<>(kafkaProperties.buildConsumerProperties())
		TestWaitUtils.waitFor({
				kafkaTestHelper.sendDirectKafkaMessage("test.topic", "data")
				consumer.subscribe(Lists.newArrayList("test.topic"))
				ConsumerRecords records = consumer.poll(0)
		return records.size() > 0
		})
	}

	static class ActiveProfilesResolver extends SystemPropertiesActiveProfilesResolver {
		ActiveProfilesResolver() {
			super(["test"])
		}
	}

}
