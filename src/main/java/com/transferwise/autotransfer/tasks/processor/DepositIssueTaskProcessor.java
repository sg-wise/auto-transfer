package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DepositIssueTaskProcessor implements ISyncTaskProcessor {

    @Autowired
    DepositIssueTransferPipeline depositIssueTransferPipeline;

    @Autowired
    JsonConverter jsonConverter;

    @Override
    public ProcessResult process(ITask task) {
        DepositIssueFoundEvent event = jsonConverter.toObject(task.getData(), DepositIssueFoundEvent.class);
        depositIssueTransferPipeline.process(event, event.getEventId(), task.getProcessingTriesCount());
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
