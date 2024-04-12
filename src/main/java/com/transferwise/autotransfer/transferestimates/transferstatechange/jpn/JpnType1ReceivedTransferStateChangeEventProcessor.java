package com.transferwise.autotransfer.transferestimates.transferstatechange.jpn;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.config.ITransferStateChangeEventProcessor;
import com.transferwise.autotransfer.transferestimates.service.TransferService;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service;
import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1ReceivedTransferStateChangeEventProcessor implements ITransferStateChangeEventProcessor {
    private final JpnType1Service jpnType1Service;
    private final TransferService transferService;

    @Override
    public boolean handlesTransferStateChangeEvent(TransferStateChangeEvent event) {
        if (!transferService.isTransferStateChangingTo(event, RequestStateName.RECEIVED)) {
            return false;
        }

        return (jpnType1Service.isJpnType1EstimateValidationLive() && jpnType1Service.isJpnType1Event(event)) ||
            (jpnType1Service.isJpnType1EstimateValidationRunningInShadowMode() && jpnType1Service.isJpnType1OrType2Event(event));
    }

    @Override
    public TaskType getTaskType(TransferStateChangeEvent transferStateChangeEvent) {
        return TaskType.SCHEDULE_ESTIMATE_VALIDATION;
    }
}
