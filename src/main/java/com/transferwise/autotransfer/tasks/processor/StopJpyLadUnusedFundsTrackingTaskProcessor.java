package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRecordService;
import com.transferwise.autotransfer.model.JpyLadUnusedFundsTrackingStopCommand;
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
public class StopJpyLadUnusedFundsTrackingTaskProcessor implements ISyncTaskProcessor {

    private final JpyLadUnusedFundsTrackingRecordService trackingRecordService;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            log.info("Processing JpyLadUnusedFundsTrackingStopCommand");
            JpyLadUnusedFundsTrackingStopCommand command = jsonConverter.toObject(task.getData(), JpyLadUnusedFundsTrackingStopCommand.class);

            Long profileId = command.profileId();
            JpyLadUnusedFundsTrackingStopCommand.StopReason stopReason = command.stopReason();

            switch (stopReason) {
                case FUNDS_USED:
                    trackingRecordService.closeTrackingFundsUsed(profileId);
                    log.info("Closed JPY LAD unused funds tracking for profile {} with reason FUNDS_USED", profileId);
                    break;
                case NEW_RECEIVE:
                    trackingRecordService.closeTrackingNewReceive(profileId);
                    trackingRecordService.startTracking(profileId);
                    log.info("Closed old tracking and started new tracking for profile {} with reason NEW_RECEIVE", profileId);
                    break;
                default:
                    log.error("Unknown stop reason: {}", stopReason);
                    return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
            }

            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception e) {
            log.error("Error processing JpyLadUnusedFundsTrackingStopCommand", e);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
