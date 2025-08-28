package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient;
import com.transferwise.autotransfer.client.bankdetailspayment.BankDetailsPaymentClient;
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@Slf4j
@AllArgsConstructor
public class CompleteHoldLimitRemediation {

    private final LaunchpadTaskService launchpadTaskService;
    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;
    private final LaunchpadTaskRecordService launchpadTaskRecordService;
    private final BalanceBackofficeClient balanceBackofficeClient;
    private final BankDetailsPaymentClient bankDetailsPaymentClient;

    public void execute(CompleteHoldLimitRemediationCommand command) {
        switch (command.method()) {
            case ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT:
                closeLaunchPadTaskAndScheduleATransfer(command.launchpadTaskId(), command.recipientId(), LaunchpadTaskClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT);
                break;
            case EXCESS_MONEY_ACCOUNT:
                closeAllOpenLaunchpadTasksAndScheduleTransfers(command.profileId(), command.recipientId());
                break;
            case REFUND_TO_SENDER:
                // We want to (in order)
                // 1. Close launchpad task
                // 2. Release the reservation
                // 3. Create the payment return with the unreserved funds
                closeLaunchpadTask(command.launchpadTaskId(), LaunchpadTaskClosingReason.REFUND_TO_SENDER);
                LaunchpadTask launchpadTask = launchpadTaskRecordService.getLaunchpadTaskById(command.launchpadTaskId());
                balanceBackofficeClient.releaseReservation(command.profileId(), launchpadTask.getBalanceReservationId());

                bankDetailsPaymentClient.createPaymentReturn(command.depositPaymentId(), command.profileId());
                break;
        }
    }

    private void closeAllOpenLaunchpadTasksAndScheduleTransfers(Long profileId, Long recipientId) {
        List<LaunchpadTask> openLaunchpadTasksForProfile = launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId);
        log.info("[CompleteHoldLimitRemediationOrchestrator] Given recipient: {} is External Account for profileId: {}, closing {} tasks for profile.",
            recipientId, profileId,
            openLaunchpadTasksForProfile.stream().map(LaunchpadTask::getId).collect(Collectors.toList()));
        for (LaunchpadTask launchpadTask : openLaunchpadTasksForProfile) {
            closeLaunchPadTaskAndScheduleATransfer(launchpadTask.getId(), recipientId, LaunchpadTaskClosingReason.EXCESS_MONEY_ACCOUNT);
        }
    }

    private void closeLaunchPadTaskAndScheduleATransfer(Long launchpadTaskId, Long recipientId, LaunchpadTaskClosingReason closingReason) {
        LaunchpadTask launchpadTask = launchpadTaskService.getLaunchpadTask(launchpadTaskId);
        scheduleTransfer(launchpadTask.getProfileId(), launchpadTask.getBalanceReservationId(), recipientId);
        closeLaunchpadTask(launchpadTask.getId(), closingReason);
    }

    private void scheduleTransfer(Long profileId, Long balanceReservationId, Long recipientId) {
        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        TransferFromBalanceReservationCommand data = new TransferFromBalanceReservationCommand(profileId, recipientId, balanceReservationId);

        UUID taskId = UUID.nameUUIDFromBytes(("transfer-from-balance-reservation-" + "complete-hold-limit-remediation" + profileId + balanceReservationId + recipientId).getBytes());
        log.info("[CompleteHoldLimitRemediation] Scheduling TRANSFER_FROM_BALANCE_RESERVATION task {} for profileId {}", taskId, profileId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            .setRunAfterTime(now));
    }

    private void closeLaunchpadTask(Long launchpadTaskId, LaunchpadTaskClosingReason closingReason) {
        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        CloseLaunchpadTaskCommand data = new CloseLaunchpadTaskCommand(launchpadTaskId, closingReason);

        UUID taskId = UUID.nameUUIDFromBytes(("close-launchpad-task-" + "complete-hold-limit-remediation" + launchpadTaskId).getBytes());
        log.info("[CompleteHoldLimitRemediation] Scheduling CLOSE_LAUNCHPAD_TASK task {} for launchpadTaskId {}", taskId, launchpadTaskId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.CLOSE_LAUNCHPAD_TASK.name())
            .setRunAfterTime(now));
    }
}
