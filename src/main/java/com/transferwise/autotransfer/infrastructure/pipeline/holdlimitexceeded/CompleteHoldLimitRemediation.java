package com.transferwise.autotransfer.infrastructure.pipeline.holdlimitexceeded;

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskService;
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.persistence.model.LaunchpadTask;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;
import java.util.UUID;

@Component
@Slf4j
@AllArgsConstructor
public class CompleteHoldLimitRemediation {

    private final LaunchpadTaskService launchpadTaskService;
    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;

    public void execute(CompleteHoldLimitRemediationCommand command) {
        LaunchpadTask launchpadTask = launchpadTaskService.getLaunchpadTask(command.launchpadTaskId());
        scheduleTransfer(launchpadTask.getProfileId(), launchpadTask.getBalanceReservationId(), command.recipientId());
        closeLaunchpadTask(launchpadTask.getId());
    }

    private void scheduleTransfer(Long profileId, Long balanceReservationId, Long recipientId) {

        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        TransferFromBalanceReservationCommand data = new TransferFromBalanceReservationCommand(profileId, recipientId, balanceReservationId);

        UUID taskId = UUID.randomUUID();
        log.info("[CompleteHoldLimitRemediation] Scheduling TRANSFER_FROM_BALANCE_RESERVATION task {} for profileId {}", taskId, profileId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            .setRunAfterTime(now));
    }

    private void closeLaunchpadTask(Long launchpadTaskId) {

        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        CloseLaunchpadTaskCommand data = new CloseLaunchpadTaskCommand(launchpadTaskId);

        UUID taskId = UUID.randomUUID();
        log.info("[CompleteHoldLimitRemediation] Scheduling CLOSE_LAUNCHPAD_TASK task {} for launcpadTaskId {}", taskId, launchpadTaskId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.CLOSE_LAUNCHPAD_TASK.name())
            .setRunAfterTime(now));
    }
}
