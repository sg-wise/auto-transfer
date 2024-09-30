package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExcessMoneyCheckTaskProcessor implements ISyncTaskProcessor {

    private final ExcessMoneyCheckPipeline excessMoneyCheckPipeline;
    private final TaskConfigurationHelper taskConfigurationHelper;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task)iTask;
        String data = new String (task.getData());

        // Temporary logic to migrate to wkp
        if (taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(task)) {
            // There is no producer with task data as DepositEvent in the codebase
            jsonConverter.toObject(task.getData(), ExcessMoneyCheckCommand.class);
            log.info("Successfully processed excess money check event with {}. Skip processing and mark task as done", task.getSubType());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        }

        try {
            if (data.contains("stepId")) {
                log.info("[ExcessMoneyCheckTaskProcessor] processing DepositEvent");
                DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);
                excessMoneyCheckPipeline.process(
                    event.getProfileId(),
                    event.getTarget().getAmount().getCurrency(),
                    event.getCreationTime(),
                    task.getId());
            } else {
                log.info("[ExcessMoneyCheckTaskProcessor] processing ExcessMoneyCheckCommand");
                ExcessMoneyCheckCommand excessMoneyCheckCommand = jsonConverter.toObject(task.getData(), ExcessMoneyCheckCommand.class);
                excessMoneyCheckPipeline.process(
                    excessMoneyCheckCommand.profileId(),
                    excessMoneyCheckCommand.excessMoneyCheckCurrency(),
                    excessMoneyCheckCommand.excessMoneyCheckTime(),
                    task.getId());
            }

            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
