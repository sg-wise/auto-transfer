package com.transferwise.autotransfer.receiveonly.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositProcessor
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.ITasksService
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v2.BalanceWithBankDetailsValue
import spock.lang.Specification
import spock.lang.Unroll

import java.time.*

class ReceiveOnlyComplianceCheckServiceTest extends Specification {

    ReceiveOnlyComplianceCheckService service
    BalanceClient balanceClient = Mock()
    NotificationService notificationService = Mock()
    ISystemOptionService systemOptionService = Mock()
    ITasksService tasksService = Mock()
    ReceiveOnlyDepositProcessor refundProcessor = Mock()
    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def setup() {
        ClockHolder.setClock(Clock.fixed(Instant.now(), ZoneOffset.UTC))
        service = new ReceiveOnlyComplianceCheckService(balanceClient, notificationService, systemOptionService, refundProcessor, tasksService)
    }

    @Unroll
    def "runComplianceCheck #outcome in #currency when balance amount is #balanceAmount on attempt #retryCount"() {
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
                    .currency(currency)
                    .amount(new MoneyValue(BigDecimal.valueOf(balanceAmount), currency))
                    .reservedAmount(new MoneyValue(BigDecimal.valueOf(0), currency))
                    .visible(true)
                    .creationTime(ZonedDateTime.now())
                    .modificationTime(ZonedDateTime.now())
                    .bankDetails(Collections.emptyList())
                    .build()))
                .build()
        when:
            var result = service.runComplianceCheck(profileId, trigger, retryCount)
        then:
            1 * balanceClient.getActiveAccount(profileId) >> Optional.of(balanceAccount)
            (shouldSendNotification ? 1 : 0) * notificationService.notify({ it.text == String.format(ReceiveOnlyComplianceCheckService.SLACK_MESSAGE, profileId, profileId, trigger, ReceiveOnlyComplianceCheckService.SLACK_GROUP_APEX_OPS_ONCALL) })
            result.isCheckSuccessful == isSuccess
        where:
            outcome                                                           | balanceAmount | currency         | retryCount || shouldSendNotification || isSuccess
            "posts slack message for non microdeposits"                       | 1000          | SiteCurrency.USD | 1L         || true                   || false
            "does not post slack message for no balance"                      | 0             | SiteCurrency.USD | 1L         || false                  || true
            "does not post slack message for microdeposits"                   | 0.4           | SiteCurrency.USD | 2L         || false                  || false
            "does not post slack message for microdeposits"                   | 0.4           | SiteCurrency.SGD | 2L         || false                  || false
            "does not post slack message for microdeposits"                   | 0.4           | SiteCurrency.NZD | 2L         || false                  || false
            "does not post slack message for microdeposits"                   | 0.4           | SiteCurrency.CAD | 2L         || false                  || false
            "does not post slack message for microdeposits"                   | 0.4           | SiteCurrency.AUD | 2L         || false                  || false
            "does not post slack message for microdeposits"                   | 0.4           | SiteCurrency.EUR | 2L         || false                  || false
            "does not post slack message for microdeposits"                   | 0.4           | SiteCurrency.GBP | 2L         || false                  || false
            "does not post slack message for microdeposits"                   | 230           | SiteCurrency.HUF | 2L         || false                  || false
            "posts slack message for possible microdeposit in non-mapped ccy" | 2.5           | SiteCurrency.MYR | 1L         || true                   || false
            "posts slack message for non microdeposits"                       | 2             | SiteCurrency.USD | 4L         || true                   || false
            "does not post slack message for microdeposits"                   | 0.4           | SiteCurrency.CAD | 2L         || false                  || false
            "posts slack message for non microdeposits"                       | 2             | SiteCurrency.CAD | 4L         || true                   || false
    }

    def "runComplianceCheck #outcome when there are multiple non zero balances and at least one is not microdeposit on retry #retryCount"() {
        given:
            def profileId = 123L
            def trigger = ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name()
            def usdBalance = BalanceWithBankDetailsValue.builder()
                .id(333L)
                .currency(SiteCurrency.USD)
                .amount(new MoneyValue(BigDecimal.valueOf(0.5), SiteCurrency.USD))
                .reservedAmount(new MoneyValue(BigDecimal.valueOf(0), SiteCurrency.USD))
                .visible(true)
                .creationTime(ZonedDateTime.now())
                .modificationTime(ZonedDateTime.now())
                .bankDetails(Collections.emptyList())
                .build()

            def audBalance = BalanceWithBankDetailsValue.builder()
                .id(334L)
                .currency(SiteCurrency.AUD)
                .amount(new MoneyValue(BigDecimal.valueOf(2), SiteCurrency.AUD))
                .reservedAmount(new MoneyValue(BigDecimal.valueOf(0), SiteCurrency.AUD))
                .visible(true)
                .creationTime(ZonedDateTime.now())
                .modificationTime(ZonedDateTime.now())
                .bankDetails(Collections.emptyList())
                .build()

            def balanceAccount = AccountResponse.builder()
                .id(111L)
                .profileId(profileId)
                .recipientId(222L)
                .creationTime(ZonedDateTime.now())
                .modificationTime(ZonedDateTime.now())
                .active(true)
                .eligible(true)
                .balances(List.of(usdBalance, audBalance))
                .build()
        when:
            var result = service.runComplianceCheck(profileId, trigger, retryCount)
        then:
            1 * balanceClient.getActiveAccount(profileId) >> Optional.of(balanceAccount)
            (shouldSendNotification ? 1 : 0) * notificationService.notify({ it.text == String.format(ReceiveOnlyComplianceCheckService.SLACK_MESSAGE, profileId, profileId, trigger, ReceiveOnlyComplianceCheckService.SLACK_GROUP_APEX_OPS_ONCALL) })
            result.isCheckSuccessful == isSuccess
        where:
            outcome               | retryCount || shouldSendNotification || isSuccess
            "posts slack message" | 1L         || true                   || false
            "posts slack message" | 5L         || true                   || false
    }

    @Unroll
    def "addReceiveOnlyComplianceCheckTask #outcome when system option returns #enabled"() {
        given:
            def profileId = 123L
            def trigger = ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name()
            ClockHolder.setClock(Clock.fixed(Instant.now(), ZoneOffset.UTC))
        when:
            service.addReceiveOnlyComplianceCheckTask(profileId, trigger, UUID.nameUUIDFromBytes("test".getBytes()), service.SCHEDULED_TASK_RUN_AFTER)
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

    @Unroll
    def "addReceiveOnlyMicroDepositComplianceCheckTask #outcome when system option returns #enabled"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def trigger = ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name()
        when:
            service.addReceiveOnlyMicroDepositComplianceCheckTask(depositEvent, trigger, UUID.nameUUIDFromBytes("test".getBytes()))
        then:
            1 * systemOptionService.getBooleanValue(SystemOptions.ENABLE_RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK, false) >> enabled
            (enabled ? 1 : 0) * tasksService.addTask({
                it.type == TaskType.RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK.name() &&
                    it.subType == trigger &&
                    it.data == jsonConverter.fromObjectToBytes(depositEvent) &&
                    it.runAfterTime == ZonedDateTime.now(ClockHolder.getClock()).plus(service.SCHEDULED_MICRO_DEPOSIT_COMPLIANCE_TASK_RUN_AFTER)
            }) >> ITasksService.AddTaskResponse.newInstance().setTaskId(UUID.randomUUID())
        where:
            outcome                  | enabled
            "adds task successfully" | true
            "does not add task"      | false
    }

    @Unroll
    def "checkAndExecuteMicroDepositRefund #outcome when balance amount is #balanceAmount #balanceCurrency"() {
        given:
            def depositEvent = EventFactory.aDepositEvent() // Deposit event is in GBP
            def uuid = UUID.randomUUID()
            def profileId = depositEvent.getProfileId()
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
                    .currency(balanceCurrency)
                    .amount(new MoneyValue(BigDecimal.valueOf(balanceAmount), balanceCurrency))
                    .reservedAmount(new MoneyValue(BigDecimal.valueOf(0), balanceCurrency))
                    .visible(true)
                    .creationTime(ZonedDateTime.now())
                    .modificationTime(ZonedDateTime.now())
                    .bankDetails(Collections.emptyList())
                    .build()))
                .build()
        when:
            var result = service.checkAndExecuteMicroDepositRefund(uuid, depositEvent, trigger)
        then:
            1 * balanceClient.getActiveAccount(profileId) >> Optional.of(balanceAccount)
            (shouldRefund ? 1 : 0) * systemOptionService.getBooleanValue(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK, false) >> true
            (shouldRefund ? 1 : 0) * refundProcessor.execute(depositEvent, uuid, ReceiveOnlyDepositProcessor.ProcessingEventType.INVALID_DEPOSIT_AMOUNT)
            (shouldRefund ? 1 : 0) * tasksService.addTask({
                it.type == TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK.name() &&
                    it.subType == trigger &&
                    it.data == jsonConverter.fromObjectToBytes(profileId) &&
                    it.runAfterTime == ZonedDateTime.now(ClockHolder.getClock()).plus(Duration.ofDays(1))
            }) >> ITasksService.AddTaskResponse.newInstance().setTaskId(UUID.randomUUID())
            result.isCheckSuccessful
        where:
            outcome                  || balanceAmount | balanceCurrency  | shouldRefund
            "refunds back to sender" || 10            | SiteCurrency.GBP | true
            "skips refund"           || 1000          | SiteCurrency.USD | false
            "skips refund"           || 0             | SiteCurrency.USD | false
    }

    def "notifyForInvalidAmount sends notification to slack for invalid amount"() {
        given:
            def depositEvent = EventFactory.DepositEventBuilder.aDepositEvent().build()
        when:
            service.notifyForInvalidAmount(depositEvent)
        then:
            1 * notificationService.notify({ it.text == String.format(ReceiveOnlyComplianceCheckService.SLACK_MESSAGE_AMOUNT_LIMIT, depositEvent.profileId, depositEvent.profileId, ReceiveOnlyComplianceCheckService.SLACK_GROUP_APEX_OPS_ONCALL) })
    }
}
