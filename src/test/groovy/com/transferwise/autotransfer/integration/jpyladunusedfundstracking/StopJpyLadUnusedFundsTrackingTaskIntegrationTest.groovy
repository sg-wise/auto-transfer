package com.transferwise.autotransfer.integration.jpyladunusedfundstracking

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.JpyLadUnusedFundsTrackingStopCommand
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTracking
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingState
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.common.domain.Country
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll

import java.time.Instant

import static org.mockito.Mockito.doReturn

class StopJpyLadUnusedFundsTrackingTaskIntegrationTest extends BaseIntegrationSpec {

    def cleanup() {
        testTaskHelper.resetTasks()
        wkpTestService.clear()
        jpyLadUnusedFundsTrackingRepository.deleteAll()
    }

    def "[WithdrawalEvent] should queue StopJpyLadUnusedFundsTrackingTask when profile has open tracking"() {
        given: "a profile with open tracking"
            def profileId = 123L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.JP])
            jpyLadUnusedFundsTrackingRepository.save(
                JpyLadUnusedFundsTracking.builder()
                    .profileId(profileId)
                    .state(JpyLadUnusedFundsTrackingState.TRACKING_STARTED)
                    .build()
            )
        and: "a withdrawal event"
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            withdrawalEvent.setProfileId(profileId)
        and: "profile client mock"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        when: "withdrawal event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        then: "task is scheduled"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.STOP_JPY_LAD_UNUSED_FUNDS_TRACKING.name(), null, 1)
        and: "verify task data"
            noExceptionThrown()
            tasks
            def command = jsonConverter.toObject(tasks[0].getData(), JpyLadUnusedFundsTrackingStopCommand.class)
            command.profileId() == profileId
    }

    @Unroll
    def "[WithdrawalEvent] should not queue StopJpyLadUnusedFundsTrackingTask when #scenario"() {
        given: "a profile"
            def profileId = 124L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.JP])
        and: "tracking record with state if specified"
            if (trackingState != null) {
                jpyLadUnusedFundsTrackingRepository.save(
                    JpyLadUnusedFundsTracking.builder()
                        .profileId(profileId)
                        .state(trackingState)
                        .closedAt(Instant.now())
                        .build()
                )
            }
        and: "a withdrawal event"
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            withdrawalEvent.setProfileId(profileId)
        and: "profile client mock"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        when: "withdrawal event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.STOP_JPY_LAD_UNUSED_FUNDS_TRACKING.name(), null, 1)
        then: "no task is scheduled"
            thrown(ConditionTimeoutException)
        where:
            scenario                                              | trackingState
            "profile has no tracking"                             | null
            "profile has closed tracking (MAX_REMINDERS)"         | JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_MAX_REMINDERS
            "profile has closed tracking (FUNDS_USED)"            | JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_FUNDS_USED
            "profile has closed tracking (NEW_RECEIVE)"           | JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_NEW_RECEIVE
    }
}
