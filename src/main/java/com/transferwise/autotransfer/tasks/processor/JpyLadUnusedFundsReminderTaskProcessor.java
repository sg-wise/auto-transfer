package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsReminderService;
import com.transferwise.autotransfer.model.JpyLadUnusedFundsReminderCommand;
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
public class JpyLadUnusedFundsReminderTaskProcessor implements ISyncTaskProcessor {

    private final JpyLadUnusedFundsReminderService reminderService;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            log.info("Processing JpyLadUnusedFundsReminderCommand");
            JpyLadUnusedFundsReminderCommand command = jsonConverter.toObject(task.getData(), JpyLadUnusedFundsReminderCommand.class);
            Long profileId = command.profileId();
            reminderService.execute(profileId);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception e) {
            log.error("Error processing JpyLadUnusedFundsReminderCommand", e);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}
