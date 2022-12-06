package com.transferwise.autotransfer.receiveonly.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.mapper.DefaultJsonConverter
import com.transferwise.common.mapper.JsonConverter
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.ITasksService
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v2.BalanceWithBankDetailsValue
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ReceiveOnlyComplianceCheckServiceTest extends Specification {

	ReceiveOnlyComplianceCheckService service
	BalanceClient balanceClient = Mock()
	NotificationService notificationService = Mock()
	ISystemOptionService systemOptionService = Mock()
	ITasksService tasksService = Mock()
	JsonConverter jsonConverter = new DefaultJsonConverter()

	def setup() {
		service = new ReceiveOnlyComplianceCheckService(balanceClient, notificationService, systemOptionService, tasksService, jsonConverter)
	}

	@Unroll
	def "runComplianceCheck #outcome when balance amount is #balanceAmount"() {
		given:
			def profileId = 123L
			def trigger = ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name()
			def balanceAccount = AccountResponse.builder()
					.id(111L)
					.profileId(profileId)
					.recipientId(222L)
					.creationTime(ZonedDateTime.now())
					.modificationTime(ZonedDateTime.now())
					.active(true)
					.eligible(true)
					.balances(List.of(BalanceWithBankDetailsValue.builder()
							.id(333L)
							.currency(SiteCurrency.USD)
							.amount(new MoneyValue(BigDecimal.valueOf(balanceAmount), SiteCurrency.USD))
							.reservedAmount(new MoneyValue(BigDecimal.valueOf(0), SiteCurrency.USD))
							.visible(true)
							.creationTime(ZonedDateTime.now())
							.modificationTime(ZonedDateTime.now())
							.bankDetails(Collections.emptyList())
							.build()))
					.build()
		when:
			var result = service.runComplianceCheck(profileId, trigger)
		then:
			1 * balanceClient.getActiveAccount(profileId) >> Optional.of(balanceAccount)
			(balanceAmount != 0 ? 1 : 0) * notificationService.notify({ it.text == String.format(ReceiveOnlyComplianceCheckService.SLACK_MESSAGE, profileId, profileId, trigger, ReceiveOnlyComplianceCheckService.SLACK_GROUP_INR_OPS) })
			result.isCheckSuccessful == isSuccess
		where:
			outcome                       || balanceAmount  | isSuccess
			"posts slack message"         || 1000           | false
			"does not post slack message" || 0              | true
	}

	@Unroll
	def "addReceiveOnlyComplianceCheckTask #outcome when system option returns #enabled"() {
		given:
			def profileId = 123L
			def trigger = ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name()
			ClockHolder.setClock(Clock.fixed(Instant.now(), ZoneOffset.UTC))
		when:
			service.addReceiveOnlyComplianceCheckTask(profileId, trigger, UUID.nameUUIDFromBytes("test".getBytes()))
		then:
			1 * systemOptionService.getBooleanValue(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK, false) >> enabled
			(enabled ? 1 : 0) * tasksService.addTask({
				it.type == TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK.name() &&
						it.subType == trigger &&
						it.data == jsonConverter.fromObjectToBytes(profileId) &&
						it.runAfterTime == ZonedDateTime.now(ClockHolder.getClock()).plus(service.SCHEDULED_TASK_RUN_AFTER)
			}) >> ITasksService.AddTaskResponse.newInstance().setTaskId(UUID.randomUUID())
		where:
			outcome                  | enabled
			"adds task successfully" | true
			"does not add task"      | false
	}

	def "isValidAmount returns #result when currency is #currency and amount is #amount"() {
		given:
			def depositEvent = EventFactory.DepositEventBuilder.aDepositEvent()
					.withSourceAmount(new MoneyValue(BigDecimal.valueOf(amount), currency))
					.build()
		when:
			def isValidAmount = service.isValidAmount(depositEvent)
		then:
			isValidAmount == result
			(!result ? 1 : 0) * notificationService.notify({ it.text == String.format(ReceiveOnlyComplianceCheckService.SLACK_MESSAGE_AMOUNT_LIMIT, depositEvent.profileId, depositEvent.profileId, ReceiveOnlyComplianceCheckService.SLACK_GROUP_INR_OPS) })
		where:
			currency         | amount | result
			SiteCurrency.USD | 1000   | true
			SiteCurrency.USD | 10001  | false
			SiteCurrency.EUR | 1000   | true
			SiteCurrency.EUR | 10001  | false
			SiteCurrency.GBP | 1000   | true
			SiteCurrency.GBP | 8001   | false
	}
}
