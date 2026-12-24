package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.holdlimit.CreateTransferFromBalanceReservation;
import com.transferwise.autotransfer.holdlimit.HoldLimitActionCompletedEventPublisher;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitActionCompletedEvent;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitTransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HoldLimitTransferFromBalanceReservationTaskProcessor implements ISyncTaskProcessor {

    private final CreateTransferFromBalanceReservation createTransferFromBalanceReservation;
    private final HoldLimitActionCompletedEventPublisher eventPublisher;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask task) {
        try {
            HoldLimitTransferFromBalanceReservationCommand command = jsonConverter.toObject(
                task.getData(),
                HoldLimitTransferFromBalanceReservationCommand.class
            );
            var result = createTransferFromBalanceReservation.execute(
                command.profileId(),
                command.recipientId(),
                command.balanceReservationId(),
                task.getId()
            );
            result.ifPresent(transfer -> eventPublisher.publish(new HoldLimitActionCompletedEvent(
                task.getId(),
                command.profileId(),
                task.getId(),
                Instant.now(),
                HoldLimitActionCompletedEvent.Action.TRANSFER_FROM_BALANCE_RESERVATION,
                new HoldLimitActionCompletedEvent.TransferFromBalanceReservationCompletedDetails(
                    command.recipientId(),
                    command.balanceReservationId(),
                    transfer.transferId()
                )
            )));
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception e) {
            log.error("[HoldLimitTransferFromBalanceReservationTaskProcessor] Error processing taskId={}", task.getId(), e);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
