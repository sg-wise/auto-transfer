package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseHoldLimitBreachTaskCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.ManualHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.autotransfer.tasks.TaskType
import org.awaitility.core.ConditionTimeoutException

import java.time.Instant

class ManualHoldLimitRemediationCompleteIntegrationTest extends BaseIntegrationSpec {

    def "Verify that correct tasks are launched when ManualHoldLimitRemediationComplete is called when launchpad task is OPEN"() {
        given:
            def recipientId = 22L
            def profileId = 10L
            def reservationId = 1L
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId).build())

            def command = ManualHoldLimitRemediationCommand.builder()
                .profileId(profileId)
                .recipientId(recipientId)
                .balanceReservationId(reservationId)
                .build()
        when:
            manualHoldLimitRemediationComplete.execute(command)
        then:
            def scheduleTransferTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null)
            def closeHoldLimitBreachTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null)

            def transferCommand = jsonConverter.toObject(scheduleTransferTask[0].getData(), TransferFromBalanceReservationCommand.class)
            def closeHoldLimitBreachTaskCommand = jsonConverter.toObject(closeHoldLimitBreachTask[0].getData(), CloseHoldLimitBreachTaskCommand.class)

            transferCommand.profileId() == profileId
            transferCommand.balanceReservationId() == reservationId
            transferCommand.recipientId() == recipientId

            closeHoldLimitBreachTaskCommand.launchpadTaskId() == holdLimitBreach.getId()
            closeHoldLimitBreachTaskCommand.closingReason() == HoldLimitBreachClosingReason.MANUALLY_CLOSED
    }

    def "Verify that correct tasks are launched when ManualHoldLimitRemediationComplete is called when launchpad task is CLOSED"() {
        given:
            def recipientId = 22L
            def profileId = 10L
            def reservationId = 1L
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId).closedAt(Instant.now()).closingReason(HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT).build())

            def command = ManualHoldLimitRemediationCommand.builder()
                .profileId(profileId)
                .recipientId(recipientId)
                .balanceReservationId(reservationId)
                .build()
        when:
            manualHoldLimitRemediationComplete.execute(command)
            def scheduleTransferTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null, 1)
            def transferCommand = jsonConverter.toObject(scheduleTransferTask[0].getData(), TransferFromBalanceReservationCommand.class)
            transferCommand.profileId() == profileId
            transferCommand.balanceReservationId() == reservationId
            transferCommand.recipientId() == recipientId
        and:
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null, 1)
        then: "CLOSE_LAUNCHPAD_TASK is not scheduled"
            thrown(ConditionTimeoutException) // Waiting for the CLOSE_LAUNCHPAD_TASK task to be scheduled
    }
}
