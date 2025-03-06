package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.model.HandleExpiredLimitsPayload;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
public class HandleExpiredLimitsTaskProcessor implements ISyncTaskProcessor {
    private final ITasksService tasksService;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    public HandleExpiredLimitsTaskProcessor(ITasksService tasksService) {
        this.tasksService = tasksService;
    }

    @Override
    public ProcessResult process(ITask task) {
        // Here we want to do three things:
        // The first is to fire off an excess money check event
        // The second is to soft block the customer IF they still have an excess money after expiry - to be confirmed
        // Notify customer that they still have excess money after expiry - IF they still have an excess money after expiry - to be confirmed

        HandleExpiredLimitsPayload payload = jsonConverter.toObject(task.getData(), HandleExpiredLimitsPayload.class);
        log.info("[LimitChangedEventTaskProcessor] Processing expired limits: {}", payload);

        if (!LimitKey.HOLD_JPY_LIMITS.equals(payload.limitKey())) {
            log.info("[LimitChangedEventTaskProcessor] Non-HOLD_JPY_LIMITS limit expiry received. Profile id - {}", payload.profileId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        }

        ExcessMoneyCheckCommand command = new ExcessMoneyCheckCommand(payload.profileId(), payload.currency(), payload.limitExpirationTime());

        tasksService.addTask(
            new ITasksService.AddTaskRequest()
                .setTaskId(UUID.randomUUID())
                .setType(TaskType.EXCESS_MONEY_CHECK.name())
                .setData(jsonConverter.fromObjectToBytes(command))
        );

        return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
    }

    @Override
    public boolean isTransactional(ITask task) {
        return ISyncTaskProcessor.super.isTransactional(task);
    }
}
