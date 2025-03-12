package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.model.HandleExpiredLimitsPayload;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
public class HandleExpiredLimitsTaskProcessor implements ISyncTaskProcessor {
    private final ITasksService tasksService;
    private final GetExcessMoney getExcessMoney;
    private final Features features;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    public static final String FEATURE_FLAG_TO_SOFT_BLOCK_CUSTOMERS_FROM_INCREASING_LIMIT = "softblock_jpn_cst_increase_limit";

    public HandleExpiredLimitsTaskProcessor(ITasksService tasksService, GetExcessMoney getExcessMoney, Features features) {
        this.tasksService = tasksService;
        this.getExcessMoney = getExcessMoney;
        this.features = features;
    }

    @Override
    public ProcessResult process(ITask task) {
        // Here we want to do three things:
        // The first is to fire off an excess money check event
        // The second is to soft block the customer IF they still have an excess money after expiry - to be confirmed
        // Notify customer that they still have excess money after expiry - IF they still have an excess money after expiry - to be confirmed

        HandleExpiredLimitsPayload payload = jsonConverter.toObject(task.getData(), HandleExpiredLimitsPayload.class);
        log.info("[HandleExpiredLimitsTaskProcessor] Processing expired limits: {}", payload);

        if (!LimitKey.HOLD_JPY_LIMITS.equals(payload.limitKey())) {
            log.info("[LimitChangedEventTaskProcessor] Non-HOLD_JPY_LIMITS limit expiry received. Profile id - {}", payload.profileId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        }

        startExcessMoneyCheckTask(payload.profileId(), payload.currency(), payload.limitExpirationTime());
        turnOnSoftBlockIfExcessMoneyExists(payload.profileId());

        return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
    }

    @Override
    public boolean isTransactional(ITask task) {
        return ISyncTaskProcessor.super.isTransactional(task);
    }

    private void startExcessMoneyCheckTask(Long profileId, SiteCurrency siteCurrency, Instant limitExpirationTime) {
        log.info("[HandleExpiredLimitsTaskProcessor] Starting excess money check task for profile id: {}", profileId);

        ExcessMoneyCheckCommand command = new ExcessMoneyCheckCommand(profileId, siteCurrency, limitExpirationTime);

        tasksService.addTask(
            new ITasksService.AddTaskRequest()
                .setTaskId(UUID.randomUUID())
                .setType(TaskType.EXCESS_MONEY_CHECK.name())
                .setData(jsonConverter.fromObjectToBytes(command))
        );
    }

    private void turnOnSoftBlockIfExcessMoneyExists(Long profileId) {
        log.info("[HandleExpiredLimitsTaskProcessor] Checking if we need to turn on soft block for profile id: {}", profileId);

        if (!getExcessMoney.exists(profileId)) return;

        boolean isEnabled = features.saveAssignmentForProfile(FEATURE_FLAG_TO_SOFT_BLOCK_CUSTOMERS_FROM_INCREASING_LIMIT, profileId, true);
        log.info("[HandleExpiredLimitsTaskProcessor] softblock turned {} for profile id {}", isEnabled ? "on" : "off", profileId);
    }
}
