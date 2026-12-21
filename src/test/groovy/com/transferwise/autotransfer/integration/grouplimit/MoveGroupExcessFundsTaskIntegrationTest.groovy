package com.transferwise.autotransfer.integration.grouplimit

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll

import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.when

class MoveGroupExcessFundsTaskIntegrationTest extends BaseIntegrationSpec {
    // This test checks whether the MoveGroupExcessFundsTask is scheduled correctly when needed with the correct MoveGroupExcessFundCommand.
    def cleanup() {
        testTaskHelper.resetTasks()
        wkpTestService.clear()
    }

    @Unroll
    def "Verify MoveGroupExcessFundsTask queued for qualifying Deposit Event for #country"() {
        given: "a profile with group limit configured"
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(profileId)
            depositEvent.getTarget().setBalanceId(balanceId)
            depositEvent.getTarget().setGroupId(groupId)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
        and: "profile country has group limit configured"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "balance exists with groupId"
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), currency, balanceId, groupId)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balanceValue))
        and: "MCA exists and has excess funds"
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                "KID",
                BigDecimal.valueOf(2500), // Exceeds limit
                currency
            )
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))
        and: "rate setup"
            rateClient.addRate(currency, currency, 1.0)
        when: "deposit event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        then: "MoveGroupExcessFundsTask is scheduled"
            def moveGroupExcessFundsTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null, 1)
        and: "verify task data"
            noExceptionThrown()
            moveGroupExcessFundsTask
            def command = jsonConverter.toObject(moveGroupExcessFundsTask[0].getData(), MoveGroupExcessFundCommand.class)
            command.profileId() == profileId
            command.balanceId() == balanceId
            command.groupId() == groupId
        where:
            country    | currency
            Country.AU | SiteCurrency.AUD
            Country.NZ | SiteCurrency.NZD
            Country.SG | SiteCurrency.SGD
    }

    @Unroll
    def "Verify MoveGroupExcessFundsTask not queued for unqualified Deposit Event when #scenario"() {
        given: "a deposit event"
            def profileId = 124L
            def balanceId = 456L
            def groupId = 789L
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(profileId)
            depositEvent.getTarget().setBalanceId(balanceId)
            depositEvent.getTarget().setGroupId(groupId)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: profileCountry])
        and: "profile setup"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "balance setup"
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), balanceCurrency, balanceId, groupId)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balanceValue))
        and: "MCA setup"
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                accountType,
                totalWorth as BigDecimal,
                balanceCurrency
            )
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))
        and: "rate setup"
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.GBP, 1.0)
        when: "deposit event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null, 1)
        then: "MoveGroupExcessFundsTask is not scheduled"
            thrown(ConditionTimeoutException)
        where:
            scenario                              | profileCountry | balanceCurrency  | accountType | totalWorth
            "profile country has no group limit"  | Country.US     | SiteCurrency.AUD | "KID"       | 2500
            "funds below limit"                   | Country.AU     | SiteCurrency.AUD | "KID"       | 500
            "funds equal limit"                   | Country.AU     | SiteCurrency.AUD | "KID"       | 2000
            "account type not in limit config"    | Country.AU     | SiteCurrency.AUD | "PERSONAL"  | 2500
    }

    @Unroll
    def "Verify MoveGroupExcessFundsTask queued for qualifying Movement Event for #country"() {
        given: "a profile with group limit configured"
            def profileId = 125L
            def balanceId = 457L
            def groupId = 790L
            def movementEvent = EventFactory.aMovementEvent()
            movementEvent.setProfileId(profileId)
            movementEvent.getTarget().setBalanceId(balanceId)
            movementEvent.getTarget().setGroupId(groupId)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
        and: "profile country has group limit configured"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "balance exists with groupId"
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), currency, balanceId, groupId)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balanceValue))
        and: "MCA exists and has excess funds"
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                "KID",
                BigDecimal.valueOf(2500), // Exceeds limit
                currency
            )
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))
        and: "rate setup"
            rateClient.addRate(currency, currency, 1.0)
        when: "movement event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_MONEY_MOVED_EVENT_TOPIC, movementEvent.stepId, movementEvent)
        then: "MoveGroupExcessFundsTask is scheduled"
            def moveGroupExcessFundsTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null, 1)
        and: "verify task data"
            noExceptionThrown()
            moveGroupExcessFundsTask
            def command = jsonConverter.toObject(moveGroupExcessFundsTask[0].getData(), MoveGroupExcessFundCommand.class)
            command.profileId() == profileId
            command.balanceId() == balanceId
            command.groupId() == groupId
        where:
            country    | currency
            Country.AU | SiteCurrency.AUD
            Country.NZ | SiteCurrency.NZD
            Country.SG | SiteCurrency.SGD
    }

    @Unroll
    def "Verify MoveGroupExcessFundsTask not queued for unqualified Movement Event when #scenario"() {
        given: "a movement event"
            def profileId = 126L
            def balanceId = 458L
            def groupId = 791L
            def movementEvent = EventFactory.aMovementEvent()
            movementEvent.setProfileId(profileId)
            movementEvent.getTarget().setBalanceId(balanceId)
            movementEvent.getTarget().setGroupId(groupId)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: profileCountry])
        and: "profile setup"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "balance setup"
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), balanceCurrency, balanceId, groupId)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balanceValue))
        and: "MCA setup"
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                accountType,
                totalWorth as BigDecimal,
                balanceCurrency
            )
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))
        and: "rate setup"
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.GBP, 1.0)
        when: "movement event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_MONEY_MOVED_EVENT_TOPIC, movementEvent.stepId, movementEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null, 1)
        then: "MoveGroupExcessFundsTask is not scheduled"
            thrown(ConditionTimeoutException)
        where:
            scenario                              | profileCountry | balanceCurrency  | accountType | totalWorth
            "profile country has no group limit"  | Country.US     | SiteCurrency.AUD | "KID"       | 2500
            "funds below limit"                   | Country.AU     | SiteCurrency.AUD | "KID"       | 500
            "funds equal limit"                   | Country.AU     | SiteCurrency.AUD | "KID"       | 2000
            "account type not in limit config"    | Country.AU     | SiteCurrency.AUD | "PERSONAL"  | 2500
    }

    @Unroll
    def "Verify MoveGroupExcessFundsTask queued for qualifying ReservationRelease Event for #country"() {
        given: "a profile with group limit configured"
            def profileId = 127L
            def balanceId = 459L
            def groupId = 792L
            def reservationReleaseEvent = EventFactory.aReservationReleaseEvent()
            reservationReleaseEvent.setProfileId(profileId)
            reservationReleaseEvent.getTarget().setBalanceId(balanceId)
            reservationReleaseEvent.getTarget().setGroupId(groupId)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
        and: "profile country has group limit configured"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "balance exists with groupId"
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), currency, balanceId, groupId)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balanceValue))
        and: "MCA exists and has excess funds"
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                "KID",
                BigDecimal.valueOf(2500), // Exceeds limit
                currency
            )
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))
        and: "rate setup"
            rateClient.addRate(currency, currency, 1.0)
        when: "reservation release event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC, reservationReleaseEvent.stepId, reservationReleaseEvent)
        then: "MoveGroupExcessFundsTask is scheduled"
            def moveGroupExcessFundsTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null, 1)
        and: "verify task data"
            noExceptionThrown()
            moveGroupExcessFundsTask
            def command = jsonConverter.toObject(moveGroupExcessFundsTask[0].getData(), MoveGroupExcessFundCommand.class)
            command.profileId() == profileId
            command.balanceId() == balanceId
            command.groupId() == groupId
        where:
            country    | currency
            Country.AU | SiteCurrency.AUD
            Country.NZ | SiteCurrency.NZD
            Country.SG | SiteCurrency.SGD
    }

    @Unroll
    def "Verify MoveGroupExcessFundsTask not queued for unqualified ReservationRelease Event when #scenario"() {
        given: "a reservation release event"
            def profileId = 128L
            def balanceId = 460L
            def groupId = 793L
            def reservationReleaseEvent = EventFactory.aReservationReleaseEvent()
            reservationReleaseEvent.setProfileId(profileId)
            reservationReleaseEvent.getTarget().setBalanceId(balanceId)
            reservationReleaseEvent.getTarget().setGroupId(groupId)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: profileCountry])
        and: "profile setup"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "balance setup"
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), balanceCurrency, balanceId, groupId)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balanceValue))
        and: "MCA setup"
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                accountType,
                totalWorth as BigDecimal,
                balanceCurrency
            )
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))
        and: "rate setup"
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.GBP, 1.0)
        when: "reservation release event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC, reservationReleaseEvent.stepId, reservationReleaseEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null, 1)
        then: "MoveGroupExcessFundsTask is not scheduled"
            thrown(ConditionTimeoutException)
        where:
            scenario                              | profileCountry | balanceCurrency  | accountType | totalWorth
            "profile country has no group limit"  | Country.US     | SiteCurrency.AUD | "KID"       | 2500
            "funds below limit"                   | Country.AU     | SiteCurrency.AUD | "KID"       | 500
            "funds equal limit"                   | Country.AU     | SiteCurrency.AUD | "KID"       | 2000
            "account type not in limit config"    | Country.AU     | SiteCurrency.AUD | "PERSONAL"  | 2500
    }
}
