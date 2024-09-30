package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.balance.interfaces.event.v2.WithdrawalEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class BalanceLimitActivationTaskProcessor implements ISyncTaskProcessor {

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    private final BalanceLimitService balanceLimitService;
    private final TaskConfigurationHelper taskConfigurationHelper;

    @Override
    public ProcessResult process(ITask task) {
        String data = new String(task.getData());
        // Temporary logic to migrate to wkp
        if (taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(task)) {
            if (data.contains("stepId")) {
                jsonConverter.toObject(task.getData(), WithdrawalEvent.class);
            } else {
                jsonConverter.toObject(task.getData(), BalanceLimitActivationCommand.class);
            }
            log.info("Successfully processed balance withdrawal event with {}. Skip processing and mark task as done", task.getSubType());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        }

        try {
            if (data.contains("stepId")) {
                WithdrawalEvent event = jsonConverter.toObject(task.getData(), WithdrawalEvent.class);
                log.info("[BalanceLimitActivationTaskProcessor] processing WithdrawalEvent");
                balanceLimitService.mcaActivate(event.getProfileId());
            } else {
                BalanceLimitActivationCommand balanceLimitActivationCommand = jsonConverter.toObject(task.getData(),
                    BalanceLimitActivationCommand.class);
                log.info("[BalanceLimitActivationTaskProcessor] processing BalanceLimitActivationCommand");
                balanceLimitService.mcaActivate(balanceLimitActivationCommand.profileId());
            }
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
