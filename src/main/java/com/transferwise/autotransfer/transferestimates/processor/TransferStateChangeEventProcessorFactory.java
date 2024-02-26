package com.transferwise.autotransfer.transferestimates.processor;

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
    private final List<ITransferStateChangeEventProcessor> transferStateChangeEventProcessors;

    public Set<String> checkHandlersAndGetTasksToBeCreated(TransferStateChangeEvent transferStateChangeEvent) {
        return transferStateChangeEventProcessors.stream()
            .filter(processor -> processor.handles(transferStateChangeEvent))
            .map(processor -> processor.getTaskType(transferStateChangeEvent))
            .collect(Collectors.toSet());
    }
}
