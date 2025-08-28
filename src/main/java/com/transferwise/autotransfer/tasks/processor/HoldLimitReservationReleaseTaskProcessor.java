package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitReservationRelease;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HoldLimitReservationReleaseTaskProcessor implements ISyncTaskProcessor {

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    private final HoldLimitReservationRelease holdLimitReservationRelease;

    @Override
    public ProcessResult process(ITask task) {
        try {
            HoldLimitReservationReleaseCommand command = jsonConverter.toObject(task.getData(),
                HoldLimitReservationReleaseCommand.class);
            log.info("[HoldLimitReservationReleaseTaskProcessor] processing HoldLimitReservationReleaseCommand for profileId: {}", command.profileId());
            holdLimitReservationRelease.execute(command);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
