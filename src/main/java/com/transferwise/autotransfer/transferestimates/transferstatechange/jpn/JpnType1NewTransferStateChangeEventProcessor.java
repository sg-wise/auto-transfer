package com.transferwise.autotransfer.transferestimates.transferstatechange.jpn;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.config.ITransferStateChangeEventProcessor;
import com.transferwise.autotransfer.tasks.config.TaskParams;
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
public class JpnType1NewTransferStateChangeEventProcessor implements ITransferStateChangeEventProcessor {
    private final TransferService transferService;
    private final JpnType1Service jpnType1Service;

    @Override
    public boolean handlesTransferStateChangeEvent(TransferStateChangeEvent event) {
        if (!transferService.isTransferStateChangingTo(event, RequestStateName.NEW)) {
            return false;
        }

        return (jpnType1Service.isJpnType1EstimateValidationLive() && jpnType1Service.isJpnType1Event(event)) ||
            (jpnType1Service.isJpnType1EstimateValidationRunningInShadowMode() && jpnType1Service.isJpnType1OrType2Event(event));
    }

    @Override
    public TaskParams getTaskParams(TransferStateChangeEvent transferStateChangeEvent) {
        return TaskParams.builder().taskType(TaskType.JPN_TYPE_1_NEW_TRANSFER_ESTIMATION).build();
    }
}
