package com.transferwise.autotransfer.transferestimates.transferstatechange.jpn;

import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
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
    private final FeatureServiceClient featureServiceClient;

    public static final String HANDLING_TRANSFER_ESTIMATES_FEATURE = "handling-transfer-estimates";

    @Override
    public boolean handlesTransferStateChangeEvent(TransferStateChangeEvent event) {
        if (!transferService.isTransferStateChangingTo(event, RequestStateName.RECEIVED)) {
            return false;
        }

        return jpnType1Service.isJpnType1Event(event) && isHandlingEstimatesFeatureEnabled(event);
    }

    @Override
    public TaskType getTaskType(TransferStateChangeEvent transferStateChangeEvent) {
        return TaskType.SCHEDULE_ESTIMATE_VALIDATION;
    }

    private boolean isHandlingEstimatesFeatureEnabled(TransferStateChangeEvent event) {
        return (event.getTransferSnapshot() != null && event.getTransferSnapshot()
            .getProfileId() != null && featureServiceClient.isEnabledForProfile(HANDLING_TRANSFER_ESTIMATES_FEATURE, event.getTransferSnapshot()
            .getProfileId()));
    }

}
