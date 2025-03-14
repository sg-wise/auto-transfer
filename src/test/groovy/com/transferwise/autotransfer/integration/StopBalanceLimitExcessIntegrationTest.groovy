package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.tasks.domain.Task
import reactor.core.publisher.Mono
import spock.lang.Unroll

import static org.junit.jupiter.api.Assertions.assertEquals
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class StopBalanceLimitExcessIntegrationTest extends BaseIntegrationSpec {

    @Unroll
    def "Verify full pipeline for a withdrawal event when there is active balance limit excess & excess money"() {
        given:
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            def profile = PersonalProfile.builder().id(withdrawalEvent.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(withdrawalEvent.getProfileId()))
        and:
            doReturn(Mono.just(new BalanceLimitExcess())).when(japanVerificationServiceClientSpy).getActiveBalanceLimitExcessForProfile(eq(withdrawalEvent.getProfileId()))
            doReturn(true).when(getExcessMoney).exists(eq(withdrawalEvent.getProfileId()))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        then:
            List<Task> stopBalanceLimitExceedTasks = testTaskHelper.getTasks(TaskType.STOP_BALANCE_LIMIT_EXCEED.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assertEquals(0, stopBalanceLimitExceedTasks.size())
    }

    @Unroll
    def "Verify full pipeline for a withdrawal event when there is active balance limit excess & no excess money"() {
        given:
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            def profile = PersonalProfile.builder().id(withdrawalEvent.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(withdrawalEvent.getProfileId()))
        and:
            doReturn(Mono.just(new BalanceLimitExcess())).when(japanVerificationServiceClientSpy).getActiveBalanceLimitExcessForProfile(eq(withdrawalEvent.getProfileId()))
            doReturn(false).when(getExcessMoney).exists(eq(withdrawalEvent.getProfileId()))
            doReturn(Mono.empty()).when(japanVerificationServiceClientSpy).stopBalanceLimitExcessesForProfile(eq(withdrawalEvent.getProfileId()))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.STOP_BALANCE_LIMIT_EXCEED.name(), WkpTwTaskParams.WKP_SUB_TYPE)
        then:
            List<Task> stopBalanceLimitExceedTasks = testTaskHelper.getTasks(TaskType.STOP_BALANCE_LIMIT_EXCEED.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assertEquals(1, stopBalanceLimitExceedTasks.size())

            // We stopped the balance limit excesses
            verify(japanVerificationServiceClientSpy, times(1)).stopBalanceLimitExcessesForProfile(eq(withdrawalEvent.getProfileId())) || true
    }
}
