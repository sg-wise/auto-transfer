package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.thbautoconversion.ThbAutoConversion;
import com.transferwise.autotransfer.model.ThbAutoConversionCommand;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ThbAutoConversionTaskProcessor implements ISyncTaskProcessor {

    private final ThbAutoConversion thbAutoConversion;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        try {
            ThbAutoConversionCommand command = jsonConverter.toObject(iTask.getData(), ThbAutoConversionCommand.class);
            log.info("[ThbAutoConversionTaskProcessor] processing ThbAutoConversionCommand for profileId: {}, sourceBalanceId: {}",
                command.profileId(), command.sourceBalanceId());
            thbAutoConversion.execute(command, iTask.getId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
