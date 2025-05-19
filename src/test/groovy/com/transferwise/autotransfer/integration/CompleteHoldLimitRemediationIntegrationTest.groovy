package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.LaunchpadTaskFactory
import java.time.Instant
import static org.mockito.Mockito.when

class CompleteHoldLimitRemediationIntegrationTest extends BaseIntegrationSpec {

    def "Verify full pipeline works for CompleteHoldLimitRemediationCommand by scheduling transfer and closing launchpad task"() {
        given:
            def recipientId = 22L
            def profileId = 10L
            def reservationId = 1L
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationId).build())
        when:
            completeHoldLimitRemediation.execute(new CompleteHoldLimitRemediationCommand(launchpadTask.getId(), recipientId))
        then:
            def scheduleTransferTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null)
            def closeLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null)

            def transferCommand = jsonConverter.toObject(scheduleTransferTask[0].getData(), TransferFromBalanceReservationCommand.class)
            def closeLaunchpadTaskCommand = jsonConverter.toObject(closeLaunchpadTask[0].getData(), CloseLaunchpadTaskCommand.class)

            transferCommand.profileId() == profileId
            transferCommand.balanceReservationId() == reservationId
            transferCommand.recipientId() == recipientId

            closeLaunchpadTaskCommand.launchpadTaskId() == launchpadTask.getId()
    }
}
