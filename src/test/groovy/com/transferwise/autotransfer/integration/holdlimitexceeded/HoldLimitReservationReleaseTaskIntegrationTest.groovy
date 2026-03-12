package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceTypeValue
import org.awaitility.core.ConditionTimeoutException
import reactor.core.publisher.Mono
import spock.lang.Unroll

import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.when

class HoldLimitReservationReleaseTaskIntegrationTest extends BaseIntegrationSpec {
    // This test checks whether the HoldLimitReservationReleaseTask is scheduled correctly when needed with the correct HoldLimitReservationReleaseCommand.
    def BALANCE_QUERY = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

    def cleanup() {
        testTaskHelper.resetTasks()
        wkpTestService.clear()
    }

    def "[ProfileUpdatedEvent] should queue HoldLimitReservationReleaseTask when"() {
        given: "profile updated event with address change"
            def profileId = 123L
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def oldProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.MY])
            def newProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.GB])

            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(["address.country"])
        and: "existing tasks setup"
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(99L).build())
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(919L).build())
        and: "mocks are set up"
            doReturn(newProfile).when(profileClient).getProfileById(profileId)
        when: "profile updated event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
        then: "task scheduling matches expectation"
            def holdLimitReservationRelease = testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name(), null, 1)
        and: "verify task data if task was scheduled"
            noExceptionThrown()
            holdLimitReservationRelease
            holdLimitReservationRelease[0].getData() == jsonConverter.fromObjectToBytes(new HoldLimitReservationReleaseCommand(profileId, HoldLimitReservationReleaseCommand.ReleaseReason.ADDRESS_CHANGE))
    }

    @Unroll
    def "[ProfileUpdatedEvent] should not queue HoldLimitReservationReleaseTask when #scenario"() {
        given: "profile updated event"
            def profileId = 124L
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def oldProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: oldCountry])
            def newProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: newCountry])

            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(updatedProperties)
        and: "existing tasks if specified"
            if (hasOpenTasks) {
                holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(99L).build())
            }
        and: "mocks are set up"
            doReturn(newProfile).when(profileClient).getProfileById(profileId)
        when: "profile updated event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name(), null, 1)
        then: "no task is scheduled"
            thrown(ConditionTimeoutException)
        where:
            scenario                                     | oldCountry   | newCountry   | updatedProperties   | hasOpenTasks
            "moving to hold-limit country"               | Country.SG   | Country.MY   | ["address.country"] | true
            "moving from non hold-limit country"         | Country.SG   | Country.AU   | ["address.country"] | true
            "non-address property updated"               | Country.MY   | Country.MY   | ["phone"]           | true
            "no open launchpad tasks for profile"        | Country.MY   | Country.GB   | ["address.country"] | false
    }

    def "[WithdrawalEvent] should queue HoldLimitReservationReleaseTask when amount is below limit"() {
        given: "a profile with open tasks"
            def profileId = 125L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.MY])
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(456L).build())
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(789L).build())
        and: "a withdrawal event"
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            withdrawalEvent.setProfileId(profileId)
        and: "excess money check returns false (not breaching limit)"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "total balance is over the MYR limit"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(19000L), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to MYR"
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
        and: "mock setup for Japan verification service client"
            when(japanVerificationServiceClientSpy.getActiveBalanceLimitExcessForProfile(anyLong()))
                .thenReturn(Mono.just(Optional.empty()))
        when: "withdrawal event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        then: "task is scheduled"
            def holdLimitReservationRelease = testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name(), null, 1)
        and: "verify task data"
            noExceptionThrown()
            holdLimitReservationRelease
            holdLimitReservationRelease[0].getData() == jsonConverter.fromObjectToBytes(new HoldLimitReservationReleaseCommand(profileId, HoldLimitReservationReleaseCommand.ReleaseReason.BELOW_HOLD_LIMIT))
    }

    @Unroll
    def "[WithdrawalEvent] should not queue HoldLimitReservationReleaseTask when #scenario"() {
        given: "a profile setup"
            def profileId = 126L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.MY])
            if (hasOpenTasks) {
                holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(456L).build())
            }
        and: "a withdrawal event"
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            withdrawalEvent.setProfileId(profileId)
        and: "mocks are set up"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "setup balance client"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(amount), SiteCurrency.MYR)))
                .when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "mock setup for currency conversion"
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
        and: "mock setup for Japan verification service client"
            when(japanVerificationServiceClientSpy.getActiveBalanceLimitExcessForProfile(anyLong())).thenReturn(Mono.just(Optional.empty()))
        when: "withdrawal event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, profileId, withdrawalEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name(), null, 1)
        then: "no task is scheduled"
            thrown(ConditionTimeoutException)
        where:
            scenario                          | hasOpenTasks | amount
            "amount still breaches limit"     | true         | 25000L
            "no open tasks for profile"       | false        | 10000L
    }

}
