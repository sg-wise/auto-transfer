package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskService;
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenLaunchpadTaskCommand;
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
public class OpenLaunchpadTaskTaskProcessor implements ISyncTaskProcessor {

    private final LaunchpadTaskService launchpadTaskService;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            OpenLaunchpadTaskCommand command = jsonConverter.toObject(task.getData(), OpenLaunchpadTaskCommand.class);
            log.info("[OpenLaunchpadTaskTaskProcessor] processing OpenLaunchpadTaskCommand for profileId: {} and reservationId: {}",
            command.profileId(), command.balanceReservationId());
            launchpadTaskService.openLaunchpadTask(
                command.profileId(),
                command.balanceReservationId(),
                command.launchpadTaskAmount(),
                command.transferId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }

}
