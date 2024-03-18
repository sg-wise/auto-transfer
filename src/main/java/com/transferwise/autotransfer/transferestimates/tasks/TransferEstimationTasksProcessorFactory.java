package com.transferwise.autotransfer.transferestimates.tasks;

import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.autotransfer.transferestimates.tasks.processor.IEstimateValidationProcessor;
import com.transferwise.autotransfer.transferestimates.tasks.processor.IScheduleEstimateValidationProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class TransferEstimationTasksProcessorFactory {
    private final List<IScheduleEstimateValidationProcessor> schedulingEstimationCalculationProcessors;
    private final Map<EstimateValidationTaskSubType, IEstimateValidationProcessor> estimateValidationProcessors;

    public TransferEstimationTasksProcessorFactory(List<IScheduleEstimateValidationProcessor> schedulingEstimationCalculationProcessors,
                                                   List<IEstimateValidationProcessor> estimateValidationProcessors) {
        this.schedulingEstimationCalculationProcessors = schedulingEstimationCalculationProcessors;
        this.estimateValidationProcessors = estimateValidationProcessors.stream()
            .collect(Collectors.toMap(IEstimateValidationProcessor::handlesValidationTaskSubtype, Function.identity()));
    }

    public List<IScheduleEstimateValidationProcessor> getHandlersForSchedulingEstimateValidation(TransferStateChangeEvent event) {
        return schedulingEstimationCalculationProcessors.stream()
            .filter(processor -> processor.schedulesEstimateValidation(event))
            .collect(Collectors.toList());
    }

    public IEstimateValidationProcessor getHandlerForEstimateValidation(EstimateValidationTaskSubType taskSubType) {
        return estimateValidationProcessors.get(taskSubType);
    }
}
