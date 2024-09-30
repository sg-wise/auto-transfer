package com.transferwise.autotransfer.transferestimates.tasks.processor;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.exception.TransferEstimatesProcessingException;
import com.transferwise.autotransfer.transferestimates.tasks.TransferEstimationTasksProcessorFactory;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.TasksService;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScheduleEstimateValidationTaskProcessor implements ISyncTaskProcessor {
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final TransferEstimationTasksProcessorFactory transferEstimationTasksProcessorFactory;
    private final TasksService tasksService;
    private final TaskConfigurationHelper taskConfigurationHelper;

    @Override
    public ProcessResult process(ITask task) {
        // Temporary logic to migrate to wkp
        if (taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(task)) {
            jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
            log.info("Successfully processed transfer state (received) change event with {}. Skip processing and mark task as done", task.getSubType());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        }
        TransferStateChangeEvent event = jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
        log.info("[ScheduleEstimatesValidationTaskProcessor] Received event for handling estimate validation: transferId: #{}, transferState: {}",
            event.getTransferId(), event.getNewState());
        try {
            handleAndGetTimeToScheduleEstimateValidation(event, task.getProcessingTriesCount()).forEach(
                dto -> createTaskForValidatingEstimates(event, dto));
        } catch (TransferEstimatesProcessingException ex) {
            log.warn(String.format("Unable to process schedule estimation task for transfer %d, try count %d, taskID: %s", event.getTransferId(),
                task.getProcessingTriesCount(), task.getId()), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }

        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }

    private List<ScheduleEstimateValidationDto> handleAndGetTimeToScheduleEstimateValidation(TransferStateChangeEvent event,
                                                                                             long processingTriesCount) {
        return transferEstimationTasksProcessorFactory.getHandlersForSchedulingEstimateValidation(event)
            .stream()
            .map(handler -> handler.getTimeToRunEstimateValidation(event, processingTriesCount))
            .collect(Collectors.toList());
    }

    private void createTaskForValidatingEstimates(TransferStateChangeEvent event,
                                                  ScheduleEstimateValidationDto scheduleEstimateValidationDto) {
        log.info("[ScheduleEstimatesValidationTaskProcessor] Creating task for validating estimates for transfer #{}, schedule {}",
            event.getTransferId(), scheduleEstimateValidationDto);
        EstimateValidationDto payload = EstimateValidationDto.fromTransferStateChangeEvent(event);
        tasksService.addTask(new ITasksService.AddTaskRequest().setTaskId(UUID.randomUUID())
            .setType(TaskType.ESTIMATE_VALIDATION.name())
            .setSubType(scheduleEstimateValidationDto.getTaskSubType()
                .name())
            .setUniqueKey("estimate-validation-" + scheduleEstimateValidationDto.getTaskSubType() + "-" + payload.getTransferId())
            .setData(jsonConverter.fromObjectToBytes(payload))
            .setRunAfterTime(scheduleEstimateValidationDto.getEstimatedTime()));
    }
}
