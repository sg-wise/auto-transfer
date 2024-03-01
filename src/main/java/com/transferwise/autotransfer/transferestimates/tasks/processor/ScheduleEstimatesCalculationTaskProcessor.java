package com.transferwise.autotransfer.transferestimates.tasks.processor;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimationValidationDto;
import com.transferwise.autotransfer.transferestimates.dto.ValidateTransferEstimatesTaskPayload;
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
public class ScheduleEstimatesCalculationTaskProcessor implements ISyncTaskProcessor {
    private final JsonConverter jsonConverter;
    private final TransferStateChangeEventProcessorFactory transferStateChangeEventProcessorFactory;
    private final TasksService tasksService;

    @Override
    public ProcessResult process(ITask task) {
        TransferStateChangeEvent event = jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
        log.info("Received event for handling estimates: transferId: {}, transferState: {}", event.getTransferId(), event.getNewState());
        handleAndGetTimeToScheduleEstimationValidation(event).forEach(dto -> createTaskForValidatingEstimates(event, dto));
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }

    private List<ScheduleEstimationValidationDto> handleAndGetTimeToScheduleEstimationValidation(TransferStateChangeEvent event) {
        return transferStateChangeEventProcessorFactory.getHandlersForSchedulingEstimationCalculation(event)
            .stream()
            .map(handler -> handler.getExpectedTimeToRunEstimationValidation(event))
            .collect(Collectors.toList());
    }

    private void createTaskForValidatingEstimates(TransferStateChangeEvent event,
                                                  ScheduleEstimationValidationDto scheduleEstimationValidationDto) {
        log.info("Creating task for validating estimates, schedule {}", scheduleEstimationValidationDto);
        ValidateTransferEstimatesTaskPayload payload = ValidateTransferEstimatesTaskPayload.fromTransferStateChangeEvent(event);
        tasksService.addTask(new ITasksService.AddTaskRequest().setTaskId(UUID.randomUUID())
            .setType(TaskType.VALIDATE_TRANSFER_ESTIMATES.name())
            .setSubType(scheduleEstimationValidationDto.getTaskSubType().name())
            .setUniqueKey("validating-transfer-estimates-" + scheduleEstimationValidationDto.getTaskSubType() + "-" + payload.getTransferId())
            .setData(jsonConverter.fromObjectToBytes(payload))
            .setRunAfterTime(scheduleEstimationValidationDto.getEstimatedTime()));
    }
}
