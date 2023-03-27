package com.transferwise.autotransfer.infrastructure.pipeline


import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.usersecurity.UserSecurityClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.PipelineTaskScheduledRetryException
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.security.v1.model.DeactivationReason
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.TaskDataSerializer
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.vo.MoneyValue
import ee.tw.rate.core.SimpleRateClient
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForJapan

class RecurringExcessMoneyCheckPipelineTest extends Specification {

    RecurringExcessMoneyCheckPipeline pipeline

    def setup() {
        pipeline = new RecurringExcessMoneyCheckPipeline()
        pipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        pipeline.tasksService = Mock(ITasksService)
        pipeline.notificationServiceClient = Mock(INotificationServiceClient)
        pipeline.profileClient = Mock(FakeProfileClient)
        pipeline.notificationService = Mock(NotificationService)
        pipeline.rateClient = Mock(SimpleRateClient)
        pipeline.japanVerificationClient = Mock(JapanVerificationServiceClientV2)
        pipeline.userSecurityClient = Mock(UserSecurityClient)
        pipeline.taskDataSerializer = new TaskDataSerializer(objectMapper: TestObjectMapper.instance)
    }

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }

    def "recurring excess money check pipeline skips profiles without excess money rule defined"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            pipeline.japanVerificationClient.stopBalanceLimitExcessesForProfile(depositEvent.getProfileId()) >> Mono.empty()
            pipeline.process(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency(), depositEvent.getCreationTime(), UUID.randomUUID(), 1L)
        then:
            1 * pipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> null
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
                pipeline.process(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency(), depositEvent.getCreationTime(), UUID.randomUUID(), 1L)
            } catch (PipelineTaskScheduledRetryException ignored) {
                retryExceptionThrown = true
            }
        then:
            1 * pipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> {
                throw new MissingExcessMoneyRecipientException(depositEvent.getProfileId(), new ExcessMoney(getDefaultTestRuleForJapan(), new MoneyValue(new BigDecimal("13.02348"), SiteCurrency.EUR)))
            }
            pipeline.japanVerificationClient.getActiveBalanceLimitExcessForProfile(depositEvent.getProfileId()) >> Mono.just(new BalanceLimitExcess(userProfileId: 1))
            profileCalls * pipeline.profileClient.getProfileById(depositEvent.getProfileId()) >> profile
            notificationCalls * pipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.JPY) >> new SimpleRateImpl(1.2)
            notificationCalls * pipeline.notificationServiceClient.sendNotification(_)
            stopStateCalls * pipeline.japanVerificationClient.stopBalanceLimitExcessesForProfile(depositEvent.getProfileId()) >> Mono.empty()
            deactivationCalls * pipeline.userSecurityClient.addDeactivation(2, DeactivationReason.BALANCE_OVER_LIMIT_AUTOMATIC)
        and:
            retryExceptionThrown == recurringCheckScheduled
        where:
            description                             | creationTime                          | notificationCalls | profileCalls | recurringCheckScheduled | deactivationCalls | stopStateCalls
            "notification 1 day post deposit"       | Instant.parse("2021-02-19T10:01:00Z") | 1                 | 1            | true                    | 0                 | 0
            "notification window falls later"       | Instant.parse("2021-01-30T11:01:00Z") | 0                 | 0            | true                    | 0                 | 0
            "notification window falls before task" | Instant.parse("2021-02-19T09:59:00Z") | 0                 | 0            | true                    | 0                 | 0
            "30 days are up, deactivate account"    | Instant.parse("2021-01-20T09:59:59Z") | 0                 | 1            | false                   | 1                 | 1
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
                pipeline.process(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency(), depositEvent.getCreationTime(), UUID.randomUUID(), 1L)
            } catch (PipelineTaskScheduledRetryException ignored) {
                retryExceptionThrown = true
            }
        then:
            1 * pipeline.excessMoneyTransferService.getExcessMoneyTransfer(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()) >> excessMoneyTransfer
            pipeline.japanVerificationClient.getActiveBalanceLimitExcessForProfile(depositEvent.getProfileId()) >> Mono.just(new BalanceLimitExcess(userProfileId: 1))
            pipeline.japanVerificationClient.stopBalanceLimitExcessesForProfile(depositEvent.getProfileId()) >> Mono.empty()
            pipeline.japanVerificationClient.getActiveBalanceLimitExcessForProfile(depositEvent.getProfileId()) >> Mono.just(new BalanceLimitExcess(userProfileId: 1))
            profileCalls * pipeline.profileClient.getProfileById(depositEvent.getProfileId()) >> profile
            notificationCalls * pipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.JPY) >> new SimpleRateImpl(1.2)
            notificationCalls * pipeline.notificationServiceClient.sendNotification({ command ->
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
            pipeline.notifyCustomer(1L, excess, ZonedDateTime.of(2021, 3, 11, 0, 0, 0, 0, ZoneId.of("Asia/Tokyo")), false)
        then:
            1 * pipeline.profileClient.getProfileById(1L) >> profile
            1 * pipeline.notificationServiceClient.sendNotification({ command ->
                command.getNotificationId().equals("balance-limit-exceed-add-recipient") &&
                        command.getPayload().get("excessAmount").get("amount") == 12 &&
                        command.getPayload().get("excessAmount").get("currency") == "JPY" &&
                        command.getPayload().get("country") == "JP" &&
                        command.getPayload().get("reminderDays") == 2 &&
                        command.getPayload().get("expiryDate") == '2021-03-11T00:00:00+09:00' &&
                        command.getPayload().get("allowanceAmount").get("amount") == 1000000 &&
                        command.getPayload().get("allowanceAmount").get("currency") == "JPY"
            })
    }

    @Unroll
    def "starts a BalanceLimitExcess if one doesn't exist for the profile"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
            depositEvent.setCreationTime(Instant.parse("2021-02-19T10:01:00Z"))
            Instant now = Instant.parse("2021-02-24T10:00:00Z")
            ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
            UUID uuid = UUID.randomUUID()
        and:
            ExcessMoney excessMoney = new ExcessMoney(getDefaultTestRuleForJapan(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR))
            Mono<BalanceLimitExcess> balanceLimitExcess = (hasActiveBalanceLimitExcess ? Mono.just(new BalanceLimitExcess(userProfileId: 1)) : Mono.empty()) as Mono<BalanceLimitExcess>
        when:
            try {
                pipeline.processExcessMoney(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency(), depositEvent.getCreationTime(), uuid, excessMoney, true)
            } catch (PipelineTaskScheduledRetryException ignored) {
                // this exception can be ignored
            }
        then:
            pipeline.japanVerificationClient.getActiveBalanceLimitExcessForProfile(depositEvent.getProfileId()) >> balanceLimitExcess
            startBalanceLimitExcess * pipeline.japanVerificationClient.startBalanceLimitExcessForProfile(depositEvent.getProfileId(), uuid.toString(), Optional.of(depositEvent.getCreationTime().atZone(ZoneOffset.UTC))) >> Mono.just(new BalanceLimitExcess(userProfileId: 1))
        where:
            description                       | hasActiveBalanceLimitExcess | startBalanceLimitExcess
            "has active balance limit excess" | true                        | 0
            "no active balance limit excess"  | false                       | 1
    }
}
