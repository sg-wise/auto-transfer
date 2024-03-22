package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn;

import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1NewTransferEstimationProcessor implements ISyncTaskProcessor {
    private final JsonConverter jsonConverter;

    @Override
    public ProcessResult process(ITask task) {
        TransferStateChangeEvent event = jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
        log.info("Consumed TSCE for type 1 transfer in new state with id: {}", event.getTransferId());
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
    }
}
