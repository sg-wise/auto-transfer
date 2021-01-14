package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.MissingExcessMoneyRecipientNotificationPipeline;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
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
public class MissingExcessMoneyRecipientNotificationTaskProcessor implements ISyncTaskProcessor {
    @Autowired
    private MissingExcessMoneyRecipientNotificationPipeline missingExcessMoneyRecipientNotificationPipeline;

    @Autowired
    private JsonConverter jsonConverter;

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task)iTask;
        DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);
        try {
            missingExcessMoneyRecipientNotificationPipeline.process(event, task.getId(), task.getProcessingTriesCount());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        }  catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException) {
            log.error("Missing excess money recipient for profile " + event.getProfileId() + "." +
                    task.getProcessingTriesCount() + " notifications sent. Will commit and retry. Exception: {}", missingExcessMoneyRecipientException);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
        catch (Exception ex) {
            log.error("Error occurred while processing Missing excess money recipient task for profile" + event.getProfileId() + ". Will commit and retry. Exception: {}", ex.getMessage());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
