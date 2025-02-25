package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.tasks.CustomTaskRetryPolicy;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.ExcessMoneyTransferFailedTaskProcessor;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ExcessMoneyTransferFailedTaskHandler implements ITaskHandler {
  
  private final ExcessMoneyTransferFailedTaskProcessor processor;
  private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(1);
  private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(
      Duration.ofMinutes(1));

  @Override
  public ITaskProcessor getProcessor(IBaseTask task) {
    return processor;
  }

  @Override
  public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
    // Due to some reason, excess transfer has failed
    // We account restrict when we retry the task 2 days later, if necessary
    ArrayList<Long> customRetriesDays = new ArrayList<>(List.of(2L));
    return new CustomTaskRetryPolicy(customRetriesDays);
  }

  @Override
  public ITaskConcurrencyPolicy getConcurrencyPolicy(IBaseTask task) {
    return concurrencyPolicy;
  }

  @Override
  public ITaskProcessingPolicy getProcessingPolicy(IBaseTask task) {
    return processingPolicy;
  }

  @Override
  public boolean handles(IBaseTask task) {
    return TaskType.EXCESS_MONEY_TRANSFER_FAILED.name().equals(task.getType());
  }


}
