package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.model.AutoDefundPartnerConfig;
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
public class PartnerBalanceAutoDefundTaskProcessor implements ISyncTaskProcessor {

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task)iTask;
        try {
            AutoDefundPartnerConfig partnerConfig = jsonConverter.toObject(task.getData(), AutoDefundPartnerConfig.class);
            log.info("[PartnerBalanceAutoDefundTaskProcessor] processing Partner balance auto defunding check task for partner: {}", partnerConfig.partnerId());
            // TODO implement the actual defunding logic here using partnerConfig
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("[PartnerBalanceAutoDefundTaskProcessor] Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
