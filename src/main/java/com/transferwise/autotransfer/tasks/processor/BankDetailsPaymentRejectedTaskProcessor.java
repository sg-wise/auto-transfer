package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.BankDetailsPaymentRejectionPipeline;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.bankdetails.payment.api.event.PaymentStateChangedEvent;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class BankDetailsPaymentRejectedTaskProcessor implements ISyncTaskProcessor {

    private final BankDetailsPaymentRejectionPipeline bankDetailsPaymentRejectedPipeline;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask task) {
        PaymentStateChangedEvent event = jsonConverter.toObject(task.getData(), PaymentStateChangedEvent.class);
        bankDetailsPaymentRejectedPipeline.process(event);
        return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
