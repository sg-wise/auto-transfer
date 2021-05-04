package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.PipelineTaskScheduledRetryException
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.balance.api.event.v2.DepositEvent
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.notifications.apiclient.clients.sqs.NotificationServiceSQSClient
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.tasks.ITasksService
import ee.tw.rate.api.SimpleRateClient
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForJapan

class RecurringExcessMoneyCheckPipelineTest extends Specification {

	RecurringExcessMoneyCheckPipeline pipeline

	def setup() {
		pipeline = new RecurringExcessMoneyCheckPipeline()
		pipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
		pipeline.tasksService = Mock(ITasksService)
		pipeline.notificationServiceClient = Mock(NotificationServiceSQSClient)
		pipeline.profileClient = Mock(FakeProfileClient)
		pipeline.notificationService = Mock(NotificationService)
		pipeline.rateClient = Mock(SimpleRateClient)
	}

	def cleanup() {
		ClockHolder.setClock(Clock.systemUTC())
	}

	def "recurring excess money check pipeline skips profiles without excess money rule defined"() {
		given:
			DepositEvent depositEvent = EventFactory.aDepositEvent()
		when:
			pipeline.process(depositEvent, UUID.randomUUID(), 1L)
		then:
			1 * pipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> null
			0 * pipeline.tasksService.addTask(_)
		and:
			noExceptionThrown()
	}

	@Unroll
	def "recurring excess money check pipeline schedules subsequent check & sends notification when missing excess money recipient exception is thrown"() {
		given:
			DepositEvent depositEvent = EventFactory.aDepositEvent()
			depositEvent.setCreationTime(creationTime)
			Instant now = Instant.parse("2021-02-20T10:00:00Z")
			ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
			boolean retryExceptionThrown = false
		and:
			Profile profile = new PersonalProfile(
					id: depositEvent.getProfileId(),
					userId: 2L
			)
		when:
			try {
				pipeline.process(depositEvent, UUID.randomUUID(), 1L)
			} catch (PipelineTaskScheduledRetryException ignored) {
				retryExceptionThrown = true
			}
		then:
			1 * pipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> {
				throw new MissingExcessMoneyRecipientException(depositEvent.getProfileId(), new ExcessMoney(getDefaultTestRuleForJapan(), new MoneyValue(new BigDecimal("13.02348"), SiteCurrency.EUR)))
			}
			profileCalls * pipeline.profileClient.getProfileById(depositEvent.getProfileId()) >> profile
			notificationCalls * pipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.JPY) >> new SimpleRateImpl(1.2)
			notificationCalls * pipeline.notificationServiceClient.createMessage(_)
			slackCalls * pipeline.notificationService.notify("Profile 3 is missing an external account. Profile has excess of 14EUR that needs to be transferred immediately")
		and:
			retryExceptionThrown == recurringCheckScheduled
		where:
			description                                | creationTime                          | notificationCalls | profileCalls | recurringCheckScheduled | slackCalls
			"notification 1 day post deposit"          | Instant.parse("2021-02-19T10:01:00Z") | 1                 | 1            | true                    | 0
			"notification 7 days post deposit"         | Instant.parse("2021-02-13T10:01:00Z") | 1                 | 1            | true                    | 0
			"notification 21 days post deposit"        | Instant.parse("2021-01-30T10:59:59Z") | 1                 | 1            | true                    | 0
			"notification window falls later"          | Instant.parse("2021-01-30T11:01:00Z") | 0                 | 0            | true                    | 0
			"notification window falls before task"    | Instant.parse("2021-02-19T09:59:00Z") | 0                 | 0            | true                    | 0
			"30 days are up, sends slack notification" | Instant.parse("2021-01-20T09:59:59Z") | 0                 | 0            | false                   | 1
	}

	@Unroll
	def "recurring excess money check pipeline schedules subsequent check & sends notification when excess money recipient is available"() {
		given:
			DepositEvent depositEvent = EventFactory.aDepositEvent()
			depositEvent.setCreationTime(creationTime)
			Instant now = Instant.parse("2021-02-20T10:00:00Z")
			ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
			boolean retryExceptionThrown = false
		and:
			Profile profile = new PersonalProfile(
					id: depositEvent.getProfileId(),
					userId: 2L
			)
			Long recipientId = 10L
			ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
					userProfileId: depositEvent.getProfileId(),
					recipientId: recipientId)
			ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
					new ExcessMoney(getDefaultTestRuleForJapan(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR)),
					excessMoneyAccountModel,
					recipientId)
		when:
			try {
				pipeline.process(depositEvent, UUID.randomUUID(), 1L)
			} catch (PipelineTaskScheduledRetryException ignored) {
				retryExceptionThrown = true
			}
		then:
			1 * pipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent) >> excessMoneyTransfer
			profileCalls * pipeline.profileClient.getProfileById(depositEvent.getProfileId()) >> profile
			notificationCalls * pipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.JPY) >> new SimpleRateImpl(1.2)
			notificationCalls * pipeline.notificationServiceClient.createMessage({ command ->
				command.getNotificationId().equals("balance-limit-exceed-add-recipient")
			})
			excessMoneyTransferCalls * pipeline.tasksService.addTask({ task ->
				task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER.name()) && task.getRunAfterTime().equals(now.atZone(ZoneId.of("Asia/Tokyo")))
			})
			0 * pipeline.notificationService.notify(_)
		and:
			retryExceptionThrown == recurringCheckScheduled
		where:
			description                                | creationTime                          | notificationCalls | profileCalls | recurringCheckScheduled | excessMoneyTransferCalls
			"notification 1 day post deposit"          | Instant.parse("2021-02-19T10:01:00Z") | 1                 | 1            | true                    | 0
			"notification 7 days post deposit"         | Instant.parse("2021-02-13T10:01:00Z") | 1                 | 1            | true                    | 0
			"notification 21 days post deposit"        | Instant.parse("2021-01-30T10:59:59Z") | 1                 | 1            | true                    | 0
			"notification window falls later"          | Instant.parse("2021-01-30T11:01:00Z") | 0                 | 0            | true                    | 0
			"notification window falls before task"    | Instant.parse("2021-02-19T09:59:00Z") | 0                 | 0            | true                    | 0

			"30 days are up, sends slack notification" | Instant.parse("2021-01-20T09:59:59Z") | 0                 | 0            | false                   | 1
	}

	@Unroll
	def "recurring excess money check pipeline populates email payload properly"() {
		given:
			Instant now = Instant.parse("2021-02-20T10:00:00Z")
			ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
		and:
			Profile profile = new PersonalProfile(
					id: 1L,
					userId: 2L
			)
			ExcessMoney excess = new ExcessMoney(getDefaultTestRuleForJapan(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR))
		when:
			pipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.JPY) >> new SimpleRateImpl(1.2)
			pipeline.notifyCustomer(1L, excess, 22, false)
		then:
			1 * pipeline.profileClient.getProfileById(1L) >> profile
			1 * pipeline.notificationServiceClient.createMessage({ command ->
				command.getNotificationId().equals("balance-limit-exceed-add-recipient") &&
						command.getPayload().get("excessAmount").get("amount") == 12 &&
						command.getPayload().get("excessAmount").get("currency") == "JPY" &&
						command.getPayload().get("country") == "jpn" &&
						command.getPayload().get("days") == 30 &&
						command.getPayload().get("allowanceAmount").get("amount") == 1000000 &&
						command.getPayload().get("allowanceAmount").get("currency") == "JPY"
			})
	}
}
