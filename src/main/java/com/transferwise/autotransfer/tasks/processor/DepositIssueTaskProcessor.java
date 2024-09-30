package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DepositIssueTaskProcessor implements ISyncTaskProcessor {

    private final DepositIssueTransferPipeline depositIssueTransferPipeline;
    private final TaskConfigurationHelper taskConfigurationHelper;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask task) {
        // Temporary logic to migrate to wkp
        if (taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(task)) {
            jsonConverter.toObject(task.getData(), DepositIssueFoundEvent.class);
            log.info("Successfully processed deposit issue found event with {}. Skip processing and mark task as done", task.getSubType());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        }
        DepositIssueFoundEvent event = jsonConverter.toObject(task.getData(), DepositIssueFoundEvent.class);
        depositIssueTransferPipeline.process(event, event.getEventId(), task.getProcessingTriesCount(), null);
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
