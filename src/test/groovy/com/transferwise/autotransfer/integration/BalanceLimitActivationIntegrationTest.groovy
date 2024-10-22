package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.common.domain.Country
import com.transferwise.profile.interfaces.PersonalProfile
import com.wise.balance.interfaces.response.AccountResponse
import java.time.LocalDateTime
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class BalanceLimitActivationIntegrationTest extends BaseIntegrationSpec {

    def "Verify full pipeline for a withdrawal event"() {
        given:
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            def profile = aMalaysianProfile(withdrawalEvent.getProfileId())
            def accountResponse = new AccountResponse.AccountResponseBuilder().profileId(withdrawalEvent.getProfileId()).active(false).build()
        and:
            doReturn(true).when(mcaDeactivationLogService).latestLogIsDeactivate(eq(withdrawalEvent.getProfileId()))
            doReturn(profile).when(profileClient).getProfileById(eq(withdrawalEvent.getProfileId()))
            doReturn(Optional.of(accountResponse)).when(balanceClient).getActiveAccount(eq(withdrawalEvent.getProfileId()))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        and:
            def balanceLimitActivationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), null, 1)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 1)
        then:
            noExceptionThrown()
            balanceLimitActivationTask[0].getData() == jsonConverter.fromObjectToBytes(new BalanceLimitActivationCommand(withdrawalEvent.getProfileId()))
    }

    def "Verify full pipeline for a investment state change event"() {
        given:
            def event = EventFactory.aInvestedBalanceInvestmentStateChangeEvent()
            event.setNewState("INVESTED")
            def profile = aSingaporeanProfile(event.getProfileId())
            def accountResponse = new AccountResponse.AccountResponseBuilder().profileId(event.getProfileId()).active(false).build()
        and:
            doReturn(true).when(mcaDeactivationLogService).latestLogIsDeactivate(eq(event.getProfileId()))
            doReturn(profile).when(profileClient).getProfileById(eq(event.getProfileId()))
            doReturn(Optional.of(accountResponse)).when(balanceClient).getActiveAccount(eq(event.getProfileId()))
            doReturn(true).when(featureServiceClient).assignForProfile(eq("investment_state_change_event_mca_activation_check"), eq(event.getProfileId()))
            doReturn(true).when(featureServiceClient).assignForProfile(eq("investment_state_change_event_excess_money_check"), eq(event.getProfileId()))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, event.profileId, event)
        and:
            def balanceLimitActivationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), null, 1)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 1)
        then:
            noExceptionThrown()
            balanceLimitActivationTask[0].getData() == jsonConverter.fromObjectToBytes(new BalanceLimitActivationCommand(event.getProfileId()))
    }

    @Unroll
    def "Verify pipeline not started for not relevant investment state change event"() {
        given:
            def event = EventFactory.aInvestedBalanceInvestmentStateChangeEvent()
            event.setNewState(newState)
            def profile = aSingaporeanProfile(event.getProfileId())
            def accountResponse = new AccountResponse.AccountResponseBuilder().profileId(event.getProfileId()).active(false).build()
        and:
            doReturn(true).when(mcaDeactivationLogService).latestLogIsDeactivate(eq(event.getProfileId()))
            doReturn(profile).when(profileClient).getProfileById(eq(event.getProfileId()))
            doReturn(Optional.of(accountResponse)).when(balanceClient).getActiveAccount(eq(event.getProfileId()))
            doReturn(isMcaActivationEnabled).when(featureServiceClient).assignForProfile(eq("investment_state_change_event_mca_activation_check"), eq(event.getProfileId()))
            doReturn(isExcessMoneyCheckEnabled).when(featureServiceClient).assignForProfile(eq("investment_state_change_event_excess_money_check"), eq(event.getProfileId()))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, event.profileId, event)
            def queue = testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 1)
        then:
            print(queue)
            thrown(ConditionTimeoutException.class)
        where:
            newState       | isMcaActivationEnabled | isExcessMoneyCheckEnabled
            "NOT_INVESTED" | true                   | true
            "NOT_INVESTED" | true                   | false
            "NOT_INVESTED" | false                  | true
            "NOT_INVESTED" | false                  | false
            "INVESTED"     | false                  | true
            "INVESTED"     | false                  | false

    }

    @Unroll
    def "Verify full pipeline for a profile updated event #description"() {
        given:
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def profileId = profileUpdatedEvent.getOldProfile().getId()
            def oldProfile = ProfileFactory.aProfileWithProperties([country: oldCountry, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([country: newCountry, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
            def accountResponse = new AccountResponse.AccountResponseBuilder().profileId(profileId).active(hasActiveAccount).build()
        and:
            doReturn(isLatestLogDeactivated).when(mcaDeactivationLogService).latestLogIsDeactivate(eq(profileId))
            doReturn(newProfile).when(profileClient).getProfileById(eq(profileId))
            doReturn(Optional.of(accountResponse)).when(balanceClient).getActiveAccount(eq(profileId))
            doReturn(hasExcessMoney).when(excessMoneyConditionService).hasExcessMoney(eq(profileId))
            doReturn(true).when(featureServiceClient).assignForProfile("profile_updated_event_reactivation_check", profileId)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
        and:
            def balanceLimitActivationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), null, 1)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 1)
        then:
            noExceptionThrown()
            balanceLimitActivationTask[0].getData() == jsonConverter.fromObjectToBytes(new BalanceLimitActivationCommand(profileUpdatedEvent.getOldProfile().getId()))
            balanceLimitService.shouldMcaActivate(profileId)
        where:
            oldCountry | newCountry | isLatestLogDeactivated | hasActiveAccount | hasExcessMoney | description
            Country.MY | Country.IN | true                   | false            | false          | "move to a country with no restriction"
            Country.MY | Country.SG | true                   | false            | false          | "no excess money in the new country"
    }

    @Unroll
    def "Verify full pipeline for cases where task is not queued #description"() {
        given:
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def profileId = profileUpdatedEvent.getOldProfile().getId()
            def oldProfile = ProfileFactory.aProfileWithProperties([country: oldCountry, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([country: newCountry, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
            def accountResponse = new AccountResponse.AccountResponseBuilder().profileId(profileId).active(hasActiveAccount).build()
        and:
            doReturn(isLatestLogDeactivated).when(mcaDeactivationLogService).latestLogIsDeactivate(eq(profileId))
            doReturn(newProfile).when(profileClient).getProfileById(eq(profileId))
            doReturn(Optional.of(accountResponse)).when(balanceClient).getActiveAccount(eq(profileId))
            doReturn(hasExcessMoney).when(excessMoneyConditionService).hasExcessMoney(eq(profileId))
            doReturn(true).when(featureServiceClient).assignForProfile("profile_updated_event_reactivation_check", profileId)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
        and:
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 1)
        then: "BALANCE_LIMIT_ACTIVATION task not created"
            thrown(ConditionTimeoutException.class)
        where:
            oldCountry | newCountry | isLatestLogDeactivated | hasActiveAccount | hasExcessMoney | description
            Country.SG | Country.SG | true                   | false            | true           | "is not an address change"
            Country.IN | Country.US | false                  | true             | false          | "not deactivated in old country"
            Country.IN | Country.SG | false                  | true             | false          | "not deactivated in old country"
            Country.MY | Country.SG | true                   | false            | true           | "has excess money in the new country and also in old country"
            Country.SG | Country.MY | false                  | true             | true           | "has excess money in the new country but not in old country"
    }

    def aMalaysianProfile(profileId) {
        PersonalProfile.builder()
            .id(profileId)
            .userId(1L)
            .address(AddressFactory.aMalaysianAddress())
            .email("jane.doe@example.com")
            .firstName("Jane")
            .lastName("Doe")
            .build()
    }

    def aSingaporeanProfile(profileId) {
        PersonalProfile.builder()
            .id(profileId)
            .userId(1L)
            .address(AddressFactory.aSingaporeanAddress())
            .email("jane.doe@example.com")
            .firstName("Jane")
            .lastName("Doe")
            .build()
    }
}
