package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline;
import com.transferwise.autotransfer.model.MissingExcessMoneyRecipientNotificationEvent;
import com.transferwise.autotransfer.persistence.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ExcessMoneyCheckTaskProcessor implements ISyncTaskProcessor {

    @Autowired
    private ExcessMoneyCheckPipeline excessMoneyCheckPipeline;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task)iTask;
        String data = new String (task.getData());

        try {
            if (data.contains("stepId")) {
                DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);
                excessMoneyCheckPipeline.process(
                    event.getProfileId(),
                    event.getTarget().getAmount().getCurrency(),
                    event.getCreationTime(),
                    task.getId());
            } else {
                ExcessMoneyCheckCommand excessMoneyCheckCommand = jsonConverter.toObject(task.getData(), ExcessMoneyCheckCommand.class);
                excessMoneyCheckPipeline.process(
                    excessMoneyCheckCommand.getProfileId(),
                    excessMoneyCheckCommand.getExcessMoneyCheckCurrency(),
                    excessMoneyCheckCommand.getExcessMoneyCheckTime(),
                    task.getId());
            }


            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
