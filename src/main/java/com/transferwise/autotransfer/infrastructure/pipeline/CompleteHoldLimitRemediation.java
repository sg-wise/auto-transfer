package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskService;
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenLaunchpadTaskCommand;
import com.transferwise.autotransfer.persistence.model.LaunchpadTask;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.service.task.interfaces.Money;
import java.time.ZonedDateTime;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@AllArgsConstructor
public class CompleteHoldLimitRemediation {

    private final LaunchpadTaskService launchpadTaskService;
    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;

    public void execute(CompleteHoldLimitRemediationCommand command) {

        LaunchpadTask launchpadTask = launchpadTaskService.getLaunchpadTask(command.launchpadTaskId());
        createTransferFromBalanceReservation(launchpadTask);
        closeLaunchpadTask(launchpadTask.getId());
    }

    private void createTransferFromBalanceReservation(LaunchpadTask launchpadTask) {
    }

    private void closeLaunchpadTask(Long launchpadTaskId) {

        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        CloseLaunchpadTaskCommand data = new CloseLaunchpadTaskCommand(launchpadTaskId);

        UUID taskId = UUID.randomUUID();
        log.info("[CompleteHoldLimitRemediation] Scheduling CLOSE_LAUNCHPAD_TASK task {}", taskId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.CLOSE_LAUNCHPAD_TASK.name())
            .setRunAfterTime(now));
    }

}
