package com.transferwise.autotransfer.transferestimates.processor;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.processor.transferstatechange.ISchedulingEstimationCalculationProcessor;
import com.transferwise.autotransfer.transferestimates.processor.transferstatechange.ITransferStateChangeEventProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TransferStateChangeEventProcessorFactory {
    private final List<ISchedulingEstimationCalculationProcessor> schedulingEstimationCalculationProcessors;
    private final List<ITransferStateChangeEventProcessor> transferStateChangeEventProcessors;

    public Set<TaskType> checkTransferStateChangeEventHandlersAndGetTasksToBeCreated(TransferStateChangeEvent transferStateChangeEvent) {
        return transferStateChangeEventProcessors.stream()
            .filter(processor -> processor.handlesTransferStateChangeEvent(transferStateChangeEvent))
            .map(processor -> processor.getTaskType(transferStateChangeEvent))
            .collect(Collectors.toSet());
    }

    public List<ISchedulingEstimationCalculationProcessor> getHandlersForSchedulingEstimationCalculation(TransferStateChangeEvent event) {
        return schedulingEstimationCalculationProcessors.stream()
            .filter(processor -> processor.handlesEstimationCalculation(event))
            .collect(Collectors.toList());
    }
}
