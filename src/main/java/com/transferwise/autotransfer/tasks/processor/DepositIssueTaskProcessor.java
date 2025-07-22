package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline;
import com.transferwise.autotransfer.model.DepositIssueParams;
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DepositIssueTaskProcessor implements ISyncTaskProcessor {

    private final DepositIssueTransferPipeline depositIssueTransferPipeline;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask task) {
        DepositIssueFoundEvent event = jsonConverter.toObject(task.getData(), DepositIssueFoundEvent.class);
        depositIssueTransferPipeline.process(DepositIssueParams.from(event), task.getProcessingTriesCount(), Actor.createAutoTransferServiceActor());
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
