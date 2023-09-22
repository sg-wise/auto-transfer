package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.BankDetailsPaymentRejectionPipeline;
import com.transferwise.bankdetails.payment.api.event.PaymentStateChangedEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BankDetailsPaymentRejectedTaskProcessor implements ISyncTaskProcessor {

    private final BankDetailsPaymentRejectionPipeline bankDetailsPaymentRejectedPipeline;
    private final JsonConverter jsonConverter;

    @Override
    public ProcessResult process(ITask task) {
        PaymentStateChangedEvent event = jsonConverter.toObject(task.getData(), PaymentStateChangedEvent.class);
        bankDetailsPaymentRejectedPipeline.process(event);
        return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
