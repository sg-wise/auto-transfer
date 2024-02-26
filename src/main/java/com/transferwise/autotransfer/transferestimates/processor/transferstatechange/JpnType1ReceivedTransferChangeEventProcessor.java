package com.transferwise.autotransfer.transferestimates.processor.transferstatechange;

import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

@Service
@RequiredArgsConstructor
public class JpnType1ReceivedTransferChangeEventProcessor implements ITransferStateChangeEventProcessor {
    private final FeatureServiceClient featureServiceClient;
    public static final String HANDLING_TRANSFER_ESTIMATES_FEATURE = "handling-transfer-estimates";

    @Override
    public boolean handles(TransferStateChangeEvent event) {
        if (!RequestStateName.RECEIVED.name()
            .equals(event.getNewState())) {
            return false;
        }

        return isJapanType1(event) && isHandlingEstimatesFeatureEnabled(event);
    }

    @Override
    public String getTaskType(TransferStateChangeEvent transferStateChangeEvent) {
        return TaskType.SCHEDULE_ESTIMATES_CALCULATION.name();
    }

    private boolean isHandlingEstimatesFeatureEnabled(TransferStateChangeEvent event) {
        return (event.getTransferSnapshot() != null && event.getTransferSnapshot()
            .getProfileId() != null && featureServiceClient.isEnabledForProfile(HANDLING_TRANSFER_ESTIMATES_FEATURE, event.getTransferSnapshot()
            .getProfileId()));
    }

    private boolean isJapanType1(TransferStateChangeEvent event) {
        if (event.getTransferSnapshot() != null && !CollectionUtils.isEmpty(event.getTransferSnapshot()
            .getAttributes())) {
            return event.getTransferSnapshot()
                .getAttributes()
                .stream()
                .anyMatch(attribute -> TransferAttributeType.LICENSE_TYPE.name()
                    .equals(attribute.getType()) && TransferAttributeValue.JP_TYPE_1.name()
                    .equals(attribute.getValue()));
        }
        return false;
    }
}
