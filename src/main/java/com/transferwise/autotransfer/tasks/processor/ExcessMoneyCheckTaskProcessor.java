package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline;
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferPipeline;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ExcessMoneyCheckTaskProcessor implements ISyncTaskProcessor {
    @Autowired
    private ExcessMoneyCheckPipeline excessMoneyCheckPipeline;

    @Autowired
    private JsonConverter jsonConverter;

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task)iTask;
        DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);
        try {
            excessMoneyCheckPipeline.process(event, task.getId(), task.getProcessingTriesCount());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
