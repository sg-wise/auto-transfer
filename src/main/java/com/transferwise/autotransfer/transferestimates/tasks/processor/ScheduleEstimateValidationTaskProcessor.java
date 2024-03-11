package com.transferwise.autotransfer.transferestimates.tasks.processor;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.processor.TransferStateChangeEventProcessorFactory;
import com.transferwise.common.mapper.JsonConverter;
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
    private final JsonConverter jsonConverter;
    private final TransferStateChangeEventProcessorFactory transferStateChangeEventProcessorFactory;
    private final TasksService tasksService;

    @Override
    public ProcessResult process(ITask task) {
        TransferStateChangeEvent event = jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
        log.info("Received event for handling estimates: transferId: {}, transferState: {}", event.getTransferId(), event.getNewState());
        handleAndGetTimeToScheduleEstimateValidation(event).forEach(dto -> createTaskForValidatingEstimates(event, dto));
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }

    private List<ScheduleEstimateValidationDto> handleAndGetTimeToScheduleEstimateValidation(TransferStateChangeEvent event) {
        return transferStateChangeEventProcessorFactory.getHandlersForSchedulingEstimateValidation(event)
            .stream()
            .map(handler -> handler.getTimeToRunEstimateValidation(event))
            .collect(Collectors.toList());
    }

    private void createTaskForValidatingEstimates(TransferStateChangeEvent event,
                                                  ScheduleEstimateValidationDto scheduleEstimateValidationDto) {
        log.info("Creating task for validating estimates, schedule {}", scheduleEstimateValidationDto);
        EstimateValidationDto payload = EstimateValidationDto.fromTransferStateChangeEvent(event);
        tasksService.addTask(new ITasksService.AddTaskRequest().setTaskId(UUID.randomUUID())
            .setType(TaskType.ESTIMATE_VALIDATION.name())
            .setSubType(scheduleEstimateValidationDto.getTaskSubType().name())
            .setUniqueKey("estimate-validation-" + scheduleEstimateValidationDto.getTaskSubType() + "-" + payload.getTransferId())
            .setData(jsonConverter.fromObjectToBytes(payload))
            .setRunAfterTime(scheduleEstimateValidationDto.getEstimatedTime()));
    }
}
