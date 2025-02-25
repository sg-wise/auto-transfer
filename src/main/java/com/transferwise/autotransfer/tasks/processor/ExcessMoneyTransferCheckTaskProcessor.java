package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferCheckPipeline;
import com.transferwise.autotransfer.model.ExcessMoneyTransferCheckEvent;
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
public class ExcessMoneyTransferCheckTaskProcessor implements ISyncTaskProcessor {
  
  private final ExcessMoneyTransferCheckPipeline excessMoneyTransferCheckPipeline;
  private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

  @Override
  public ProcessResult process(ITask iTask) {
    Task task = (Task)iTask;
    try {
      log.info("[ExcessMoneyTransferCheckTaskProcessor] processing ExcessMoneyTransferCheckEvent");
      ExcessMoneyTransferCheckEvent event = jsonConverter.toObject(task.getData(), ExcessMoneyTransferCheckEvent.class);
      excessMoneyTransferCheckPipeline.process(event.getExcessMoneyTransferId(), event.getExcessMoneyProfileId(), event.getEventTriggerCurrency());
      return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    } catch (Exception ex) {
      log.error("[ExcessMoneyTransferCheckTaskProcessor] Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
      return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
    }
  }

}
