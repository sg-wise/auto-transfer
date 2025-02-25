package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService;
import com.transferwise.autotransfer.model.ExcessMoneyTransfer;
import com.transferwise.autotransfer.model.ExcessMoneyTransferFailedEvent;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExcessMoneyTransferCheckPipeline {
  
  private final ExcessMoneyTransferService excessMoneyTransferService;
  private final ITasksService tasksService;
  private final ITaskDataSerializer taskDataSerializer;

  public void process(Long transferId, Long excessMoneyProfileId, SiteCurrency depositCurrency) {
    // TODO: Check transfer status using transferId instead of checking if profile is still above limits
    
    Optional<ExcessMoneyTransfer> maybeExcessMoneyTransfer = excessMoneyTransferService.getExcessMoneyTransfer(excessMoneyProfileId, depositCurrency);
    if (maybeExcessMoneyTransfer.isEmpty()) {
      log.info("[ExcessMoneyTransferCheckPipeline] No excess money found for profile {}", excessMoneyProfileId);
      return;
    }
    
    scheduleExcessMoneyTransferFailedTask(excessMoneyProfileId, depositCurrency);
  }

  private void scheduleExcessMoneyTransferFailedTask(Long excessMoneyProfileId, SiteCurrency depositCurrency) {
    log.info("[ExcessMoneyTransferCheckPipeline] Scheduling EXCESS_MONEY_TRANSFER_FAILED task for profileId {}", excessMoneyProfileId);

    ExcessMoneyTransferFailedEvent data = new ExcessMoneyTransferFailedEvent(excessMoneyProfileId, depositCurrency);

    tasksService.addTask(new ITasksService
        .AddTaskRequest()
        .setTaskId(UUID.randomUUID())
        .setData(taskDataSerializer.serializeToJson(data))
        .setType(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()));
  }
}
