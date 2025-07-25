package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.ManualHoldLimitRemediationCommand;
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
import java.util.Optional;
import java.util.UUID;

@Component
@Slf4j
@AllArgsConstructor
public class ManualHoldLimitRemediationComplete {

    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;
    private final LaunchpadTaskRecordService launchpadTaskRecordService;

    public void execute(ManualHoldLimitRemediationCommand command) {
        log.info("[ManualHoldLimitRemediationComplete] Running manual HoldLimitRemediation for profileId: {}, to recipient {}, with balanceReservationId {}", command.profileId(), command.recipientId(), command.balanceReservationId());
        scheduleTransfer(command.profileId(), command.recipientId(), command.balanceReservationId());
        closeLaunchpadTaskIfOpen(command.balanceReservationId());
    }

    private void closeLaunchpadTaskIfOpen(Long balanceReservationId) {
        Optional<LaunchpadTask> launchpadTaskOptional = launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(balanceReservationId);
        if (launchpadTaskOptional.isPresent()) {
            LaunchpadTask launchpadTask = launchpadTaskOptional.get();
            if (launchpadTask.getClosedAt() == null) {
                log.info("[ManualHoldLimitRemediationComplete] Closing open launchpad task with ID: {} for balanceReservationId: {}", launchpadTask.getId(), balanceReservationId);
                closeLaunchpadTask(launchpadTask.getId());
            } else {
                log.info("[ManualHoldLimitRemediationComplete] Launchpad task with ID: {} for balanceReservationId: {} is already closed.", launchpadTask.getId(), balanceReservationId);
            }
        }
    }

    private void scheduleTransfer(Long profileId, Long recipientId, Long balanceReservationId) {
        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        TransferFromBalanceReservationCommand data = new TransferFromBalanceReservationCommand(profileId, recipientId, balanceReservationId);

        UUID taskId = UUID.randomUUID();
        log.info("[ManualHoldLimitRemediationComplete] Scheduling TRANSFER_FROM_BALANCE_RESERVATION task {} for profileId {} to recipient {} and for balanceReservationId {}", taskId, profileId, recipientId, balanceReservationId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            .setRunAfterTime(now));
    }

    private void closeLaunchpadTask(Long launchpadTaskId) {
        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        CloseLaunchpadTaskCommand data = new CloseLaunchpadTaskCommand(launchpadTaskId, LaunchpadTaskClosingReason.MANUALLY_CLOSED);

        UUID taskId = UUID.randomUUID();
        log.info("[ManualHoldLimitRemediationComplete] Scheduling CLOSE_LAUNCHPAD_TASK task {} for launchpadTaskId {} ", taskId, launchpadTaskId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.CLOSE_LAUNCHPAD_TASK.name())
            .setRunAfterTime(now));
    }
}
