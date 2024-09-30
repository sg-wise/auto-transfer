package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.profile.interfaces.PersonalProfile
import com.wise.balance.interfaces.response.AccountResponse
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
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), null, 20)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.BALANCE_LIMIT_ACTIVATION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 20)
        then:
            noExceptionThrown()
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

}
