package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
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

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task)iTask;
        try {
            log.info("[ExcessMoneyCheckTaskProcessor] processing ExcessMoneyCheckCommand");
            ExcessMoneyCheckCommand excessMoneyCheckCommand = jsonConverter.toObject(task.getData(), ExcessMoneyCheckCommand.class);
            excessMoneyCheckPipeline.process(
                excessMoneyCheckCommand.profileId(),
                excessMoneyCheckCommand.excessMoneyCheckCurrency(),
                excessMoneyCheckCommand.excessMoneyCheckTime(),
                task.getId(),
                excessMoneyCheckCommand.shouldDeactivateImmediately()
                );
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
