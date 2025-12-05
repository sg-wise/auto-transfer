package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.tasks.domain.Task
import com.wise.balance.interfaces.event.v2.StepEvent
import spock.lang.Ignore
import spock.lang.Unroll

import static org.junit.jupiter.api.Assertions.assertEquals
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class StopJpyLimitTrackingActivityIntegrationTest extends BaseIntegrationSpec {

    static DEFAULT_JPY_HOLDING_LIMIT = 1_000_000L

    @Unroll
    def "When there is a withdrawal event for a JP profile holding less than 1M and is actively being tracked, STOP_JPY_LIMIT_ACTIVITY_TRACKING event is fired and event gets stopped"() {
        given:
            StepEvent initialEvent = EventFactory.aDepositEvent()
            jpyDefaultHoldingLimitTrackingActivityRepository.save(
                JpyDefaultHoldingLimitTrackingActivity.builder()
                    .userProfileId(initialEvent.getProfileId())
                    .startedAt(initialEvent.getCreationTime())
                    .startedByStepId(initialEvent.getStepId())
                    .startedByTransactionId(initialEvent.getTransactionId())
                    .build()
            )
        and:
            StepEvent event = EventFactory.aWithdrawalEvent()
            event.setProfileId(initialEvent.getProfileId())

            def profile = PersonalProfile.builder().id(event.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(event.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", event.getProfileId())

            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT - 1L), SiteCurrency.JPY))).when(balanceClient).getProfileBalances(eq(event.getProfileId()), any())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, event.stepId, event)
        then:
            List<Task> tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.STOP_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assertEquals(1, tasks.size())
        when:
            testTaskHelper.waitForTaskToFinish(TaskType.STOP_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
        then:
            List<JpyDefaultHoldingLimitTrackingActivity> trackingActivityList = jpyDefaultHoldingLimitTrackingActivityRepository.findAllByUserProfileId(event.getProfileId())
            trackingActivityList.size() == 1
            trackingActivityList.get(0).userProfileId == event.getProfileId()
            trackingActivityList.get(0).startedAt == initialEvent.getCreationTime()
            trackingActivityList.get(0).startedByStepId == initialEvent.getStepId()
            trackingActivityList.get(0).startedByTransactionId == initialEvent.getTransactionId()
            trackingActivityList.get(0).stoppedAt == event.getCreationTime()
            trackingActivityList.get(0).stopReason == "BALANCE_UNDER_LIMIT"
    }

    @Unroll
    def "When there is a withdrawal event for a JP profile holding still more than 1M and is actively being tracked, STOP_JPY_LIMIT_ACTIVITY_TRACKING event is not fired"() {
        given:
            StepEvent initialEvent = EventFactory.aDepositEvent()
            jpyDefaultHoldingLimitTrackingActivityRepository.save(
                JpyDefaultHoldingLimitTrackingActivity.builder()
                    .userProfileId(initialEvent.getProfileId())
                    .startedAt(initialEvent.getCreationTime())
                    .startedByStepId(initialEvent.getStepId())
                    .startedByTransactionId(initialEvent.getTransactionId())
                    .build()
            )
        and:
            StepEvent event = EventFactory.aWithdrawalEvent()
            event.setProfileId(initialEvent.getProfileId())

            def profile = PersonalProfile.builder().id(event.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(event.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", event.getProfileId())

            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT + 1L), SiteCurrency.JPY))).when(balanceClient).getProfileBalances(eq(event.getProfileId()), any())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, event.stepId, event)
        then:
            testTasksService.interceptNewTasks { it -> it.getType() == TaskType.STOP_JPY_LIMIT_ACTIVITY_TRACKING.name() }
            testTasksService.getInterceptedNewTasks().size() == 0
    }

    @Ignore
    @Unroll
    def "When there is a withdrawal event for a JP profile holding less than 1M and is actively being tracked, but event is out of order/ old, STOP_JPY_LIMIT_ACTIVITY_TRACKING event is fired and event is not stopped"() {
        given:
            StepEvent initialEvent = EventFactory.aDepositEvent()
            jpyDefaultHoldingLimitTrackingActivityRepository.save(
                JpyDefaultHoldingLimitTrackingActivity.builder()
                    .userProfileId(initialEvent.getProfileId())
                    .startedAt(initialEvent.getCreationTime())
                    .startedByStepId(initialEvent.getStepId())
                    .startedByTransactionId(initialEvent.getTransactionId())
                    .build()
            )
        and:
            StepEvent event = EventFactory.aWithdrawalEvent()
            event.setProfileId(initialEvent.getProfileId())
            // Main difference
            event.setCreationTime(initialEvent.getCreationTime().minusSeconds(1))

            def profile = PersonalProfile.builder().id(event.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(event.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", event.getProfileId())

            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT - 1L), SiteCurrency.JPY))).when(balanceClient).getProfileBalances(eq(event.getProfileId()), any())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, event.stepId, event)
        then:
            List<Task> tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.STOP_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assertEquals(1, tasks.size())
        when:
            testTaskHelper.waitForTaskToFinish(TaskType.STOP_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
        then:
            List<JpyDefaultHoldingLimitTrackingActivity> trackingActivityList = jpyDefaultHoldingLimitTrackingActivityRepository.findAllByUserProfileId(event.getProfileId())
            trackingActivityList.size() == 1
            trackingActivityList.get(0).userProfileId == event.getProfileId()
            trackingActivityList.get(0).startedAt == initialEvent.getCreationTime()
            trackingActivityList.get(0).startedByStepId == initialEvent.getStepId()
            trackingActivityList.get(0).startedByTransactionId == initialEvent.getTransactionId()
            trackingActivityList.get(0).stoppedAt == null
            trackingActivityList.get(0).stopReason == null
    }

    def "STOP_JPY_LIMIT_ACTIVITY_TRACKING event isn't fired for missing profiles"() {
        given:
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            doReturn(null).when(profileClient).getProfileById(eq(withdrawalEvent.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", withdrawalEvent.getProfileId())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        then:
            testTasksService.interceptNewTasks { it -> it.getType() == TaskType.STOP_JPY_LIMIT_ACTIVITY_TRACKING.name() }
            testTasksService.getInterceptedNewTasks().size() == 0
    }
}
