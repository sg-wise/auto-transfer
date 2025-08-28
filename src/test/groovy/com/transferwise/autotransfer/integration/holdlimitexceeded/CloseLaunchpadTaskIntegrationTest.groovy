package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll

import java.time.Instant

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.*

class CloseLaunchpadTaskIntegrationTest extends BaseIntegrationSpec {

    def cleanup() {
        testTaskHelper.resetTasks()
        wkpTestService.clear()
    }

    def "Verify full pipeline works for CloseLaunchpadTaskCommand"() {
        given:
            def profileId = 11L
            def reservationId = 3L
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationId).build())
        and:
            launchpadTask.getClosedAt() == null
        and:
            doNothing().when(taskServiceClient).saveTask(any())
        when:
            testTaskHelper.submitTask(TaskType.CLOSE_LAUNCHPAD_TASK.name(),
                null,
                new CloseLaunchpadTaskCommand(launchpadTask.getId()))
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null, 1)
        and:
            verify(taskServiceClient, times(1)).saveTask(any())
            launchpadTaskRepository.findLaunchpadTaskById(launchpadTask.getId()).getClosedAt() != null
    }

    def "Verify full pipeline works for CloseLaunchpadTaskCommand created by qualifying reservationReleaseEvent"() {
        given:
            def profileId = 11L
            def reservationReleaseEvent = EventFactory.aReservationReleaseEvent()
            reservationReleaseEvent.setProfileId(profileId)
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationReleaseEvent.getTransactionId()).build())
        and:
            doNothing().when(taskServiceClient).saveTask(any())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC, reservationReleaseEvent.stepId, reservationReleaseEvent)
        then:
            def closeLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null)
            def closeLaunchpadTaskCommand = jsonConverter.toObject(closeLaunchpadTask[0].getData(), CloseLaunchpadTaskCommand.class)
            closeLaunchpadTaskCommand.launchpadTaskId() == launchpadTask.getId()
            closeLaunchpadTaskCommand.closingReason() == LaunchpadTaskClosingReason.RESERVATION_RELEASED
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null, 1)
        and:
            verify(taskServiceClient, times(1)).saveTask(any())
            launchpadTaskRepository.findLaunchpadTaskById(launchpadTask.getId()).getClosedAt() != null
    }

    @Unroll
    def "Verify full CloseLaunchpadTask not created unqualifying reservationReleaseEvent due to: #description"() {
        given:
            def profileId = 11L
            def reservationReleaseEvent = EventFactory.aReservationReleaseEvent()
            reservationReleaseEvent.setProfileId(profileId)
            def reservationId = doesLaunchpadTaskExist ? reservationReleaseEvent.getTransactionId() : 999L
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationId).closedAt(closedAt).build())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC, reservationReleaseEvent.stepId, reservationReleaseEvent)
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null, 1)
        then:
            thrown(ConditionTimeoutException)
        where:
            description                        | doesLaunchpadTaskExist | closedAt
            "launchpad task does not exist"    | false                  | null
            "launchpad task is already closed" | true                   | Instant.now()
    }
}
