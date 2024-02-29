package com.transferwise.autotransfer.transferestimates.tasks.processor;

import com.transferwise.autotransfer.transferestimates.dto.ValidateTransferEstimatesTaskPayload;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ValidatingTransferEstimatesTaskProcessor implements ISyncTaskProcessor {
    private final JsonConverter jsonConverter;

    @Override
    public ProcessResult process(ITask task) {
        //TODO: Implement the logic for validating estimates and initiating cancellation.
        ValidateTransferEstimatesTaskPayload event = jsonConverter.toObject(task.getData(), ValidateTransferEstimatesTaskPayload.class);
        log.info("Received event for validating estimates: transferId: {}", event.getTransferId());
        return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }

}
