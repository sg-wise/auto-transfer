package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.MissingExcessMoneyRecipientNotificationPipeline;
import com.transferwise.autotransfer.infrastructure.service.MissingExcessMoneyRecipientException;
import com.transferwise.autotransfer.model.MissingExcessMoneyRecipientNotificationEvent;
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
public class MissingExcessMoneyRecipientNotificationTaskProcessor implements ISyncTaskProcessor {
    @Autowired
    private MissingExcessMoneyRecipientNotificationPipeline missingExcessMoneyRecipientNotificationPipeline;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    @Override
    public ProcessResult process(ITask iTask) {

        Task task = (Task) iTask;
        String data = new String (task.getData());
        Long profileId = null;
        // The missingExcessMoneyRecipientNotification task will stop during the max email tries. We will fire off 1 last deactivation event if necessary.
        try {
            if (data.contains("stepId")) {
                log.info("[MissingExcessMoneyRecipientNotificationTaskProcessor] processing DepositEvent");
                DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);
                profileId = event.getProfileId();
                missingExcessMoneyRecipientNotificationPipeline.process(event.getProfileId(), event.getProfileId(),
                    event.getTarget().getAmount().getCurrency(), task.getProcessingTriesCount(), false);
            } else {
                log.info("[MissingExcessMoneyRecipientNotificationTaskProcessor] processing MissingExcessMoneyRecipientNotificationEvent");
                MissingExcessMoneyRecipientNotificationEvent event = jsonConverter.toObject(task.getData(), MissingExcessMoneyRecipientNotificationEvent.class);
                profileId = event.getEventProfileId();
                missingExcessMoneyRecipientNotificationPipeline.process(event.getEventProfileId(), event.getExcessMoneyProfileId(),
                    event.getEventCurrency(), task.getProcessingTriesCount(), event.isShouldDeactivateImmediately());
            }
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);

        } catch (MissingExcessMoneyRecipientException missingExcessMoneyRecipientException) {
            log.info("Missing excess money recipient for profile {}. {} notifications sent. Will commit and retry.",
                profileId, task.getProcessingTriesCount());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        } catch (Exception ex) {
            log.error("Error occurred while processing Missing excess money recipient task for profile {}. Will commit and retry. Exception {}", profileId, ex.getMessage(), ex);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
