package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferFailedException;
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferFailedPipeline;
import com.transferwise.autotransfer.model.ExcessMoneyTransferFailedEvent;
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
public class ExcessMoneyTransferFailedTaskProcessor implements ISyncTaskProcessor {

  private final ExcessMoneyTransferFailedPipeline excessMoneyTransferFailedPipeline;
  private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

  @Override
  public ProcessResult process(ITask iTask) {
    Task task = (Task)iTask;
    Long profileId = null;
    try {
      log.info("[ExcessMoneyTransferFailedTaskProcessor] processing ExcessMoneyTransferFailedEvent");
      ExcessMoneyTransferFailedEvent event = jsonConverter.toObject(task.getData(), ExcessMoneyTransferFailedEvent.class);
      profileId = event.getExcessMoneyProfileId();
      excessMoneyTransferFailedPipeline.process(profileId, event.getEventTriggerCurrency(), task.getProcessingTriesCount());
      return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    } catch (ExcessMoneyTransferFailedException ex) {
      log.info("[ExcessMoneyTransferFailedTaskProcessor] Notification to withdraw excess money sent to profileId {}, processingTriesCount {}. Will commit and retry.", 
          profileId, task.getProcessingTriesCount());
      return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
    } catch (Exception ex) {
      log.error("[ExcessMoneyTransferFailedTaskProcessor] Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
      return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
    }
  }
}
