package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferPipeline;
import com.transferwise.autotransfer.model.ExcessMoneyTransferEvent;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
@Slf4j
@Component
public class ExcessMoneyTransferTaskProcessor implements ISyncTaskProcessor {

    @Autowired
    private ExcessMoneyTransferPipeline excessMoneyTransferPipeline;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task)iTask;
        String data = new String (task.getData());
        try {
            // temporary support for deposit events
            if (data.contains("stepId")) {
                log.info("[ExcessMoneyTransferTaskProcessor] processing DepositEvent");
                DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);
                excessMoneyTransferPipeline.process(event.getProfileId(), event.getProfileId(),
                    event.getTarget().getAmount().getCurrency(), task.getId());
            } else {
                log.info("[ExcessMoneyTransferTaskProcessor] processing ExcessMoneyTransferEvent");
                ExcessMoneyTransferEvent event = jsonConverter.toObject(task.getData(), ExcessMoneyTransferEvent.class);
                excessMoneyTransferPipeline.process(event.getEventTriggerProfileId(), event.getExcessMoneyProfileId(),
                    event.getEventTriggerCurrency(), task.getId());
            }
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
