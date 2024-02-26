package com.transferwise.autotransfer.transferestimates.tasks.processor;

import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScheduleEstimatesCalculationTaskProcessor implements ISyncTaskProcessor {
    private final JsonConverter jsonConverter;

    @Override
    public ProcessResult process(ITask task) {
        //TODO Implement these changes in ASIA-10045
        TransferStateChangeEvent event = jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
        log.info("Received event for handling estimates: transferId: {}, transferState: {}", event.getTransferId(), event.getNewState());
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
