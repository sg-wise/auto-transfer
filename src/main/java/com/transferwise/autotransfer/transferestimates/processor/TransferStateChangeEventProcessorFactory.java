package com.transferwise.autotransfer.transferestimates.processor;

import com.transferwise.autotransfer.transferestimates.processor.transferstatechange.IScheduleEstimateValidationProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TransferStateChangeEventProcessorFactory {
    private final List<IScheduleEstimateValidationProcessor> schedulingEstimateValidationProcessors;

    public List<IScheduleEstimateValidationProcessor> getHandlersForSchedulingEstimateValidation(TransferStateChangeEvent event) {
        return schedulingEstimateValidationProcessors.stream()
            .filter(processor -> processor.schedulesEstimateValidation(event))
            .collect(Collectors.toList());
    }
}
