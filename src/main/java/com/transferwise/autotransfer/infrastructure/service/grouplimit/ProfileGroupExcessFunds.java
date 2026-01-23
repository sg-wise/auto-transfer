package com.transferwise.autotransfer.infrastructure.service.grouplimit;

import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit;
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand;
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

@Component
@Slf4j
@AllArgsConstructor
public class ProfileGroupExcessFunds {

    private GetGroupLimit getGroupLimit;
    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;

    public void execute(Long profileId) {
        List<MoneyHeldGroupLimit> applicableLimits = getGroupLimit.execute(profileId);
        if (applicableLimits.isEmpty()) {
            log.info("No group limits found for profileId: {}", profileId);
            return;
        }

        for (MoneyHeldGroupLimit groupLimit : applicableLimits) {
            log.info("Found group limit for profileId: {}. Group limit: {}", profileId, groupLimit);
            moveGroupExcessFunds(profileId, groupLimit.groupId());
        }
        log.info("Scheduled MOVE_GROUP_EXCESS_FUND tasks for profileId: {} for {} group limits.", profileId, applicableLimits.size());
    }

    private void moveGroupExcessFunds(Long profileId, Long groupId) {
        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        MoveGroupExcessFundCommand data = new MoveGroupExcessFundCommand(profileId, null, groupId);

        UUID taskId = UUID.randomUUID();
        log.info("[ProfileGroupExcessFunds] Scheduling MOVE_GROUP_EXCESS_FUND task {} for profileId {}", taskId, profileId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.MOVE_GROUP_EXCESS_FUND.name())
            .setRunAfterTime(now));
    }
}
