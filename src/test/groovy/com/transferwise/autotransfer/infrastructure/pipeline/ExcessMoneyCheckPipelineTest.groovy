package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.TaskDataSerializer
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.vo.LedgerEntryValue
import com.wise.balance.interfaces.vo.MoneyValue
import ee.tw.rate.core.SimpleRateClient
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForJapan
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore

class ExcessMoneyCheckPipelineTest extends Specification {

    ExcessMoneyCheckPipeline excessMoneyCheckPipeline
    String MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE = "missing_external_account_email_notification_feature";

    def setup() {
        excessMoneyCheckPipeline = new ExcessMoneyCheckPipeline()
        excessMoneyCheckPipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        excessMoneyCheckPipeline.excessMoneyConditionService = Mock(ExcessMoneyConditionService)
        excessMoneyCheckPipeline.tasksService = Mock(ITasksService)
        excessMoneyCheckPipeline.featureServiceClient = Mock(FeatureServiceClient)
        excessMoneyCheckPipeline.rateClient = Mock(SimpleRateClient)
        excessMoneyCheckPipeline.japanVerificationClient = Mock(JapanVerificationServiceClientV2)
        excessMoneyCheckPipeline.taskDataSerializer = new TaskDataSerializer(objectMapper: TestObjectMapper.instance)
        excessMoneyCheckPipeline.japanVerificationClient.getActiveBalanceLimitExcessForProfile(_) >> Mono.empty()
    }

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }

    def "excess money check pipeline skips profiles without excess money"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            excessMoneyCheckPipeline.process(depositEvent.getProfileId(),
                depositEvent.getTarget().getAmount().getCurrency(),
                depositEvent.getCreationTime(),
                UUID.randomUUID())
        then:
            1 * excessMoneyCheckPipeline.excessMoneyTransferService.getExcessMoneyTransferList(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> List.of()
            0 * excessMoneyCheckPipeline.tasksService.addTask(_)
    }

    def "excess money check pipeline creates the transfer when needed with external account and missing external account email notification feature on"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: 20L])),
                    excessMoneyAccountModel,
                    recipientId)
        and:
            excessMoneyCheckPipeline.featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
                    depositEvent.getProfileId()) >> true
        when:
            excessMoneyCheckPipeline.process(depositEvent.getProfileId(),
                depositEvent.getTarget().getAmount().getCurrency(),
                depositEvent.getCreationTime(),
                UUID.randomUUID())
        then:
            1 * excessMoneyCheckPipeline.excessMoneyTransferService.getExcessMoneyTransferList(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> List.of(excessMoneyTransfer)
            1 * excessMoneyCheckPipeline.tasksService.addTask(_)
    }

    def "excess money check pipeline creates the transfer when needed with external account and missing external account email notification feature off"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: 20L])),
                    excessMoneyAccountModel,
                    recipientId)
        and:
            excessMoneyCheckPipeline.featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
                    depositEvent.getProfileId()) >> false
        when:
            excessMoneyCheckPipeline.process(depositEvent.getProfileId(),
                depositEvent.getTarget().getAmount().getCurrency(),
                depositEvent.getCreationTime(),
                UUID.randomUUID())
        then:
            1 * excessMoneyCheckPipeline.excessMoneyTransferService.getExcessMoneyTransferList(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> List.of(excessMoneyTransfer)
            1 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER.name()) })
    }

    def "excess money check pipeline creates recurring money check for buffer based RefundFrequency"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleForJapan(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: depositEvent.getProfileId()])),
                    excessMoneyAccountModel,
                    recipientId)
        and:
            excessMoneyCheckPipeline.rateClient.getRate(SiteCurrency.GBP, SiteCurrency.JPY) >> new SimpleRateImpl(1.2)
        when:
            excessMoneyCheckPipeline.process(depositEvent.getProfileId(),
                depositEvent.getTarget().getAmount().getCurrency(),
                depositEvent.getCreationTime(),
                UUID.randomUUID())
        then:
            1 * excessMoneyCheckPipeline.excessMoneyTransferService.getExcessMoneyTransferList(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> List.of(excessMoneyTransfer)
            1 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.RECURRING_EXCESS_MONEY_CHECK.name()) })
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER.name()) })
            1 * excessMoneyCheckPipeline.japanVerificationClient.startBalanceLimitExcessForProfile(depositEvent.getProfileId(), _, _) >> Mono.just(new BalanceLimitExcess(userProfileId: 1))
    }

    def "excess money check pipeline creates recurring money check for buffer based RefundFrequency if external account is missing"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        and:
            excessMoneyCheckPipeline.rateClient.getRate(SiteCurrency.GBP, SiteCurrency.JPY) >> new SimpleRateImpl(1.2)
        when:
            excessMoneyCheckPipeline.process(depositEvent.getProfileId(),
                depositEvent.getTarget().getAmount().getCurrency(),
                depositEvent.getCreationTime(),
                UUID.randomUUID())
        then:
            1 * excessMoneyCheckPipeline.excessMoneyTransferService.getExcessMoneyTransferList(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >>
                List.of(new ExcessMoneyTransfer(new ExcessMoney(getDefaultTestRuleForJapan(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: depositEvent.getProfileId()])), null, null))
            1 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.RECURRING_EXCESS_MONEY_CHECK.name()) })
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER.name()) })
            1 * excessMoneyCheckPipeline.japanVerificationClient.startBalanceLimitExcessForProfile(depositEvent.getProfileId(), _, _) >> Mono.just(new BalanceLimitExcess(userProfileId: 1))
    }

    def "excess money check pipeline doesn't create recurring money check if there's an existing active record"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            LedgerEntryValue target = EventFactory.DepositEventBuilder.aBalanceLedgerEntryValue()
            target.setAmount(new MoneyValue(new BigDecimal(100_000), SiteCurrency.GBP))
            depositEvent.setTarget(target)
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: depositEvent.getProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleForJapan(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: depositEvent.getProfileId()])),
                    excessMoneyAccountModel,
                    recipientId)
        and:
            excessMoneyCheckPipeline.japanVerificationClient.getActiveBalanceLimitExcessForProfile(_) >> Mono.just(new BalanceLimitExcess(userProfileId: 1))
        when:
            excessMoneyCheckPipeline.process(depositEvent.getProfileId(),
                depositEvent.getTarget().getAmount().getCurrency(),
                depositEvent.getCreationTime(),
                UUID.randomUUID())
        then:
            1 * excessMoneyCheckPipeline.excessMoneyTransferService.getExcessMoneyTransferList(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> List.of(excessMoneyTransfer)
            1 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.RECURRING_EXCESS_MONEY_CHECK.name()) })
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER.name()) })
            1 * excessMoneyCheckPipeline.japanVerificationClient.startBalanceLimitExcessForProfile(depositEvent.getProfileId(), _, _) >> Mono.just(new BalanceLimitExcess(userProfileId: 1))
    }

    def "excess money check pipeline schedules notification when missing excess money recipient"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        and:
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: depositEvent.getProfileId()])),
                    null,
                    null)
        and:
            excessMoneyCheckPipeline.featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
                    depositEvent.getProfileId()) >> true
        when:
            excessMoneyCheckPipeline.process(depositEvent.getProfileId(),
                depositEvent.getTarget().getAmount().getCurrency(),
                depositEvent.getCreationTime(),
                UUID.randomUUID())
        then:
            1 * excessMoneyCheckPipeline.excessMoneyTransferService.getExcessMoneyTransferList(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> List.of(excessMoneyTransfer)
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER.name()) })
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.RECURRING_EXCESS_MONEY_CHECK.name()) })
            1 * excessMoneyCheckPipeline.tasksService.addTask({ task ->
                task.getType().equals(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name()) && task.getRunAfterTime() == null
            })
    }

    def "excess money check pipeline does not schedule notification for partner profiles using dummy email"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        and:
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: depositEvent.getProfileId(), creatorClientId: "tigerbrokers-cards"])),
                    null,
                    null)
        and:
            excessMoneyCheckPipeline.featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
                    depositEvent.getProfileId()) >> true
        when:
            excessMoneyCheckPipeline.process(depositEvent.getProfileId(),
                depositEvent.getTarget().getAmount().getCurrency(),
                depositEvent.getCreationTime(),
                UUID.randomUUID())
        then:
            1 * excessMoneyCheckPipeline.excessMoneyTransferService.getExcessMoneyTransferList(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> List.of(excessMoneyTransfer)
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER.name()) })
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.RECURRING_EXCESS_MONEY_CHECK.name()) })
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name()) })
    }

    def "excess money check pipeline schedules transfers for each excess money transfer returned containing a recipient"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        and:
            ExcessMoneyTransfer excessMoneyTransfer1 = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: depositEvent.getProfileId()])),
                    new ExcessMoneyAccountModel(
                            userProfileId: depositEvent.getProfileId(),
                            recipientId: 10L),
                    10L)

            ExcessMoneyTransfer excessMoneyTransfer2 = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: depositEvent.getProfileId()])),
                    new ExcessMoneyAccountModel(
                            userProfileId: 20L,
                            recipientId: 30L),
                    30L)
        and:
            excessMoneyCheckPipeline.featureServiceClient.isEnabledForProfile(MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE,
                    depositEvent.getProfileId()) >> true
        when:
            excessMoneyCheckPipeline.process(depositEvent.getProfileId(),
                depositEvent.getTarget().getAmount().getCurrency(),
                depositEvent.getCreationTime(),
                UUID.randomUUID())
        then:
            1 * excessMoneyCheckPipeline.excessMoneyTransferService.getExcessMoneyTransferList(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> List.of(excessMoneyTransfer1, excessMoneyTransfer2)
            2 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER.name())})
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.RECURRING_EXCESS_MONEY_CHECK.name()) })
            0 * excessMoneyCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name()) })
    }

    @Unroll
    def "getNextTaskRuntime() returns 11:30PM at refund TZ time"() {
        given:
            ClockHolder.setClock(Clock.fixed(LocalDateTime.of(LocalDate.of(2021, 3, 5), currentTimeOfDayUTC).toInstant(ZoneOffset.UTC), ZoneOffset.UTC))
        when:
            def nextDailyTaskTime = excessMoneyCheckPipeline.getNextTaskRuntime(
                    new ExcessMoneyRefundRule.RefundTime(refundFrequency, refundTz, null)
            )
        then:
            nextDailyTaskTime == expectedNextRunTime

        where:
            refundFrequency                                             | refundTz                    | currentTimeOfDayUTC      || expectedNextRunTime
            // utc 12PM, sgt 8PM - run immediately
            ExcessMoneyRefundRule.RefundTime.RefundFrequency.IMMEDIATE  | ZoneId.of("Asia/Singapore") | LocalTime.of(12, 0)   || ZonedDateTime.of(2021, 3, 5, 20, 0, 0, 0, ZoneId.of("Asia/Singapore"))

            // utc 10AM, sgt 6PM - run at EOD 11:30PM SGT
            ExcessMoneyRefundRule.RefundTime.RefundFrequency.END_OF_DAY | ZoneId.of("Asia/Singapore") | LocalTime.of(10, 0)   || ZonedDateTime.of(2021, 3, 5, 23, 30, 0, 0, ZoneId.of("Asia/Singapore"))

            // utc 3:59PM, sgt 11:59PM - run immediately at 11:59PM SGT
            ExcessMoneyRefundRule.RefundTime.RefundFrequency.END_OF_DAY | ZoneId.of("Asia/Singapore") | LocalTime.of(15, 59)  || ZonedDateTime.of(2021, 3, 5, 23, 59, 0, 0, ZoneId.of("Asia/Singapore"))

            // utc 4PM, sgt T+1 00:00AM - run T+1 at 11:30PM SGT
            ExcessMoneyRefundRule.RefundTime.RefundFrequency.END_OF_DAY | ZoneId.of("Asia/Singapore") | LocalTime.of(16, 0, 0) || ZonedDateTime.of(2021, 3, 6, 23, 30, 0, 0, ZoneId.of("Asia/Singapore"))
    }
}
