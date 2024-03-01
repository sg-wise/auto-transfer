package com.transferwise.autotransfer.transferestimates.processor;

import com.transferwise.autotransfer.transferestimates.processor.transferstatechange.ISchedulingEstimationCalculationProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TransferStateChangeEventProcessorFactory {
    private final List<ISchedulingEstimationCalculationProcessor> schedulingEstimationCalculationProcessors;

    public List<ISchedulingEstimationCalculationProcessor> getHandlersForSchedulingEstimationCalculation(TransferStateChangeEvent event) {
        return schedulingEstimationCalculationProcessors.stream()
            .filter(processor -> processor.handlesEstimationCalculation(event))
            .collect(Collectors.toList());
    }
}
