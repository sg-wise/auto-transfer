package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseHoldLimitBreachTaskCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll

import java.time.Instant

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.*

class CloseHoldLimitBreachIntegrationTest extends BaseIntegrationSpec {

    def cleanup() {
        testTaskHelper.resetTasks()
        wkpTestService.clear()
    }

    def "Verify full pipeline works for CloseHoldLimitBreachCommand"() {
        given:
            def profileId = 11L
            def reservationId = 3L
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId).build())
        and:
            holdLimitBreach.getClosedAt() == null
        and:
            doReturn(ProfileFactory.aProfileWithProperties(id: profileId)).when(profileClient).getProfileById(profileId)
            doNothing().when(taskServiceClient).saveTask(any())
        when:
            testTaskHelper.submitTask(TaskType.CLOSE_LAUNCHPAD_TASK.name(),
                null,
                new CloseHoldLimitBreachTaskCommand(holdLimitBreach.getId()))
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null, 1)
        and:
            verify(taskServiceClient, times(1)).saveTask(any())
            holdLimitBreachRepository.findHoldLimitBreachById(holdLimitBreach.getId()).getClosedAt() != null
    }

    def "Verify full pipeline works for CloseLaunchpadTaskCommand created by qualifying reservationReleaseEvent"() {
        given:
            def profileId = 11L
            def reservationReleaseEvent = EventFactory.aReservationReleaseEvent()
            reservationReleaseEvent.setProfileId(profileId)
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationReleaseEvent.getTransactionId()).build())
        and:
            doReturn(ProfileFactory.aProfileWithProperties(id: profileId)).when(profileClient).getProfileById(profileId)
            doNothing().when(taskServiceClient).saveTask(any())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC, reservationReleaseEvent.stepId, reservationReleaseEvent)
        then:
            def closeHoldLimitBreachTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null)
            def closeHoldLimitBreachTaskCommand = jsonConverter.toObject(closeHoldLimitBreachTask[0].getData(), CloseHoldLimitBreachTaskCommand.class)
            closeHoldLimitBreachTaskCommand.launchpadTaskId() == holdLimitBreach.getId()
            closeHoldLimitBreachTaskCommand.closingReason() == HoldLimitBreachClosingReason.RESERVATION_RELEASED
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null, 1)
        and:
            verify(taskServiceClient, times(1)).saveTask(any())
            holdLimitBreachRepository.findHoldLimitBreachById(holdLimitBreach.getId()).getClosedAt() != null
    }

    @Unroll
    def "Verify full CloseHoldLimitBreach not created unqualifying reservationReleaseEvent due to: #description"() {
        given:
            def profileId = 11L
            def reservationReleaseEvent = EventFactory.aReservationReleaseEvent()
            reservationReleaseEvent.setProfileId(profileId)
            def reservationId = doesLaunchpadTaskExist ? reservationReleaseEvent.getTransactionId() : 999L
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId).closedAt(closedAt).build())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC, reservationReleaseEvent.stepId, reservationReleaseEvent)
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null, 1)
        then:
            thrown(ConditionTimeoutException)
        where:
            description                              | doesLaunchpadTaskExist | closedAt
            "holdLimitBreach task does not exist"    | false                  | null
            "holdLimitBreach task is already closed" | true                   | Instant.now()
    }
}
