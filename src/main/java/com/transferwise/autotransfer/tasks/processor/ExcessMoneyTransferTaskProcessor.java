package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ExcessMoneyTransferTaskProcessor implements ISyncTaskProcessor {
    @Autowired
    @Qualifier("excess_money_transfer_pipeline")
    private AutoTransferPipeline excessMoneyTransferPipeline;

    @Autowired
    private JsonConverter jsonConverter;

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task)iTask;
        DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);
        try {
            excessMoneyTransferPipeline.process(event, task.getId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
