package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding;


import com.transferwise.autotransfer.infrastructure.service.BankingPartnerBalanceAutoDefundingService;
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
public class PartnerBalanceDefundFlowTaskProcessor implements ISyncTaskProcessor {

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    private final BankingPartnerBalanceAutoDefundingService defundingService;

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task)iTask;
        try {
            log.info("[PartnerBalanceDefundFlowTaskProcessor] processing PartnerBalanceDefundFlowTask");
            DefundingFlowData taskData = jsonConverter.toObject(task.getData(), DefundingFlowData.class);
            defundingService.execute(taskData.partnerConfig(), task.getId(), taskData.balanceId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
