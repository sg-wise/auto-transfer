package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.balance.interfaces.event.v2.WithdrawalEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class BalanceLimitActivationTaskProcessor implements ISyncTaskProcessor {
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    @Autowired
    private BalanceLimitService balanceLimitService;

    @Override
    public ProcessResult process(ITask task) {
        WithdrawalEvent event = jsonConverter.toObject(task.getData(), WithdrawalEvent.class);
        log.info("[BalanceLimitActivationTaskProcessor] Beginning mca activation for {}", event.getProfileId());
        balanceLimitService.mcaActivate(event.getProfileId());
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
