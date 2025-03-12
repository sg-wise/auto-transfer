package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.RecurringExcessMoneyCheckPipeline;
import com.transferwise.autotransfer.model.RecurringExcessMoneyEvent;
import com.transferwise.autotransfer.tasks.PipelineTaskScheduledRetryException;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class RecurringExcessMoneyCheckTaskProcessor implements ISyncTaskProcessor {

    @Autowired
    private RecurringExcessMoneyCheckPipeline pipeline;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        Long profileId = null;
        try {
            log.info("[RecurringExcessMoneyCheckTaskProcessor] processing RecurringExcessMoneyEvent");
            RecurringExcessMoneyEvent event = jsonConverter.toObject(task.getData(), RecurringExcessMoneyEvent.class);
            profileId = event.getDepositProfileId();
            pipeline.process(event.getDepositProfileId(),
                event.getDepositCurrency(), event.getDepositCreationTime(), task.getId(), task.getProcessingTriesCount(), event.getBalanceLimitExcessId());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (PipelineTaskScheduledRetryException e1) {
            log.info(e1.getMessage());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        } catch (Exception e2) {
            log.error("Error occurred while processing {} task for profile {}.", TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), profileId, e2);
            throw e2;
        }
    }
}
