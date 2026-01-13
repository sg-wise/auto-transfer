package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.grouplimit.MoveGroupExcessFunds;
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand;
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
public class MoveGroupExcessFundTaskProcessor implements ISyncTaskProcessor {

    private final MoveGroupExcessFunds moveGroupExcessFunds;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            MoveGroupExcessFundCommand command = jsonConverter.toObject(task.getData(), MoveGroupExcessFundCommand.class);
            log.info("[MoveGroupExcessFundTaskProcessor] processing MoveGroupExcessFundCommand for profileId: {}, balanceId: {} and groupId: {}",
                command.profileId(), command.balanceId(), command.groupId());
            moveGroupExcessFunds.execute(command.profileId(), command.balanceId(), command.groupId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }
}

