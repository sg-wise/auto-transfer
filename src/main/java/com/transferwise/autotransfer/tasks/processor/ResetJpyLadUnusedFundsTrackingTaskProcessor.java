package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRecordService;
import com.transferwise.autotransfer.model.JpyLadUnusedFundsTrackingResetCommand;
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
public class ResetJpyLadUnusedFundsTrackingTaskProcessor implements ISyncTaskProcessor {

    private final JpyLadUnusedFundsTrackingRecordService trackingRecordService;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            log.info("Processing JpyLadUnusedFundsTrackingResetCommand");
            JpyLadUnusedFundsTrackingResetCommand command = jsonConverter.toObject(task.getData(), JpyLadUnusedFundsTrackingResetCommand.class);

            Long profileId = command.profileId();

            trackingRecordService.closeTrackingNewReceive(profileId);
            trackingRecordService.startTracking(profileId);
            log.info("Reset JPY LAD unused funds tracking for profile {} due to NEW_RECEIVE", profileId);

            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception e) {
            log.error("Error processing JpyLadUnusedFundsTrackingResetCommand", e);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
