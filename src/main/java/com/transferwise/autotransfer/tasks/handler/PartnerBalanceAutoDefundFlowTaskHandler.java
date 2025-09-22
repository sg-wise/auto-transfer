package com.transferwise.autotransfer.tasks.handler;

import static com.transferwise.autotransfer.tasks.TaskType.PARTNER_BALANCE_AUTO_DEFUND_FLOW_EXECUTION;

import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnerBalanceDefundFlowTaskProcessor;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PartnerBalanceAutoDefundFlowTaskHandler implements ITaskHandler {

    private final PartnerBalanceDefundFlowTaskProcessor processor;
    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(1);
    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));

    @Override
    public ITaskProcessor getProcessor(IBaseTask task) {
        return processor;
    }

    @Override
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        return new ExponentialTaskRetryPolicy()
            .setDelay(Duration.ofSeconds(60))
            .setMultiplier(2)
            .setMaxCount(5)
            .setMaxDelay(Duration.ofMinutes(5));
    }

    @Override
    public ITaskConcurrencyPolicy getConcurrencyPolicy(IBaseTask task) {
        return concurrencyPolicy;
    }

    @Override
    public ITaskProcessingPolicy getProcessingPolicy(IBaseTask task) {
        return processingPolicy;
    }

    @Override
    public boolean handles(IBaseTask task) {
        return PARTNER_BALANCE_AUTO_DEFUND_FLOW_EXECUTION.name().equals(task.getType());
    }
}
