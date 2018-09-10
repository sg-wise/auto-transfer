package com.transferwise.autotransfer.service.messaging;

import com.fasterxml.jackson.databind.ObjectMapper

import com.transferwise.balance.api.event.DepositEvent
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.tasks.test.ITestTasksService
import lombok.extern.slf4j.Slf4j
import org.awaitility.Duration
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.kafka.core.KafkaTemplate

import java.time.Instant
import java.util.concurrent.TimeUnit

import static com.transferwise.fx.payment.SiteCurrency.GBP
import static org.hamcrest.core.Is.is
import static org.hamcrest.core.IsEqual.equalTo
import static org.awaitility.Awaitility.await

@Slf4j
public class DepositEventIntegrationTest extends BaseMessagingIntegrationTest {

	@Autowired
	private ITestTasksService taskService

	@Autowired
	private ObjectMapper objectMapper

	@Autowired
	private KafkaTemplate kafkaTemplate

	def setup() {
		taskService.reset()
		taskService.interceptNewTasks( { true })
	}

	def "deposit message is successfully processed"() {
		given:
		def topic = "balance.transactionStep.deposit"
		def messageData = aDepositEvent()
		System.out.println("testing");
		when:
		kafkaTemplate.send(topic, objectMapper.writeValueAsString(messageData))
		await().with().pollInterval(Duration.FIVE_HUNDRED_MILLISECONDS)
				.and().with().pollDelay(Duration.FIVE_HUNDRED_MILLISECONDS)
				.atMost(5, TimeUnit.SECONDS).until({ taskService.getInterceptedNewTasks().size() }, is(equalTo(1)))
		then:
		def newTasks = taskService.getInterceptedNewTasks()
		newTasks.size() == 1
	}

	private static DepositEvent aDepositEvent() {
		DepositEvent.builder()
				.stepId(138)
				.transactionId(102938)
				.accountId(1029378)
				.profileId(109283)
				.amount(new MoneyValue(10.0, GBP))
				.channelReferenceId("some")
				.channelName("TRANSFER")
				.creationTime(Instant.now())
				.availableBalancesAfter([new MoneyValue(10.0, GBP)])
			.build()
	}
}
