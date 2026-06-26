package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.holdlimit.HoldLimitActionCompletedEventPublisher;
import com.transferwise.autotransfer.holdlimit.HoldLimitRefundService;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitActionCompletedEvent;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand;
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
public class HoldLimitRefundTaskProcessor implements ISyncTaskProcessor {

    private final HoldLimitRefundService holdLimitRefundService;
    private final HoldLimitActionCompletedEventPublisher eventPublisher;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask task) {
        try {
            HoldLimitRefundCommand command = jsonConverter.toObject(task.getData(), HoldLimitRefundCommand.class);
            var result = holdLimitRefundService.refund(command, task.getId());
            eventPublisher.publish(new HoldLimitActionCompletedEvent(
                task.getId(),
                command.profileId(),
                task.getId(),
                Instant.now(),
                HoldLimitActionCompletedEvent.Action.REFUND,
                new HoldLimitActionCompletedEvent.RefundCompletedDetails(
                    command.transferIdToRefund(),
                    command.balanceReservationId(),
                    result.withdrawalTransactionId()
                )
            ));
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception e) {
            log.error("[HoldLimitRefundTaskProcessor] Error processing taskId={}", task.getId(), e);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
