package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.holdlimit.AutoConversion;
import com.transferwise.autotransfer.holdlimit.HoldLimitActionCompletedEventPublisher;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitActionCompletedEvent;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionCommand;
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
public class HoldLimitAutoConversionTaskProcessor implements ISyncTaskProcessor {

    private final AutoConversion autoConversion;
    private final HoldLimitActionCompletedEventPublisher eventPublisher;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask task) {
        try {
            HoldLimitAutoConversionCommand command = jsonConverter.toObject(task.getData(), HoldLimitAutoConversionCommand.class);
            var result = autoConversion.execute(command, task.getId());
            eventPublisher.publish(new HoldLimitActionCompletedEvent(
                task.getId(),
                command.profileId(),
                task.getId(),
                Instant.now(),
                HoldLimitActionCompletedEvent.Action.AUTO_CONVERSION,
                new HoldLimitActionCompletedEvent.AutoConversionCompletedDetails(
                    command.userId(),
                    command.sourceBalanceId(),
                    command.amount(),
                    command.currency(),
                    command.targetCurrency(),
                    result.quoteId(),
                    result.conversionId(),
                    command.transferId()
                )
            ));
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception e) {
            log.error("[HoldLimitAutoConversionTaskProcessor] Error processing taskId={}", task.getId(), e);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
