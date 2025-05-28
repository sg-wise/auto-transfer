package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.holdlimitexceeded.CreateTransferFromBalanceReservation;
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand;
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
public class TransferFromBalanceReservationTaskProcessor implements ISyncTaskProcessor {

    private final CreateTransferFromBalanceReservation createTransferFromBalanceReservation;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            TransferFromBalanceReservationCommand transferCommand = jsonConverter.toObject(task.getData(),
                TransferFromBalanceReservationCommand.class);
            log.info("[TransferFromBalanceReservationTaskProcessor] processing TransferFromBalanceReservationCommand for profileId: {}",
                transferCommand.profileId());
            createTransferFromBalanceReservation.execute(
                transferCommand.profileId(),
                transferCommand.recipientId(),
                transferCommand.balanceReservationId()
            );
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}

