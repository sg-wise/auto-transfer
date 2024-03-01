package com.transferwise.autotransfer.transferestimates.processor.transferstatechange;

import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.config.ITransferStateChangeEventProcessor;
import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimationValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.ValidateEstimatesTaskSubType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient;
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto;
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2;
import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.time.ZonedDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1ReceivedTransferChangeEventProcessor implements ITransferStateChangeEventProcessor, ISchedulingEstimationCalculationProcessor {
    private final JapanVerificationServiceClientV2 japanVerificationServiceClientV2;
    private final DeliveryEstimatorClient deliveryEstimatorClient;
    private final FeatureServiceClient featureServiceClient;
    public static final String HANDLING_TRANSFER_ESTIMATES_FEATURE = "handling-transfer-estimates";

    @Override
    public boolean handlesTransferStateChangeEvent(TransferStateChangeEvent event) {
        return handlesEstimationCalculation(event);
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

    @Override
    public boolean handlesEstimationCalculation(TransferStateChangeEvent event) {
        if (!RequestStateName.RECEIVED.name()
            .equals(event.getNewState())) {
            return false;
        }

        return isJapanType1(event) && isHandlingEstimatesFeatureEnabled(event);
    }

    @Override
    public ScheduleEstimationValidationDto getExpectedTimeToRunEstimationValidation(TransferStateChangeEvent transferStateChangeEvent) {
        List<HistoricalEstimationDto> historicalEstimatesForTransfer = fetchHistoricalEstimates(transferStateChangeEvent);
        ScheduleEstimationValidationDto scheduleEstimationValidationDto =
            processHistoricalEstimatesAndGetScheduleTime(historicalEstimatesForTransfer, transferStateChangeEvent);
        persistDetailsInJvs(scheduleEstimationValidationDto, transferStateChangeEvent);
        return scheduleEstimationValidationDto;
    }

    private void persistDetailsInJvs(ScheduleEstimationValidationDto scheduleEstimationValidationDto,
                                     TransferStateChangeEvent transferStateChangeEvent) {
        //TODO Call JVS API to save the details. (separate PR)
    }

    private ScheduleEstimationValidationDto processHistoricalEstimatesAndGetScheduleTime(List<HistoricalEstimationDto> historicalEstimatesForTransfer,
                                                                                         TransferStateChangeEvent transferStateChangeEvent) {
        //TODO Add logic to process and get the time for scheduling validation. (separate PR)
        return ScheduleEstimationValidationDto.builder()
            .estimatedTime(ZonedDateTime.now(ClockHolder.getClock()))
            .taskSubType(ValidateEstimatesTaskSubType.JAPAN_TYPE_1)
            .build();
    }

    private List<HistoricalEstimationDto> fetchHistoricalEstimates(TransferStateChangeEvent transferStateChangeEvent) {
        log.info("Fetching historical estimates for transfer: {}", transferStateChangeEvent.getTransferId());
        return deliveryEstimatorClient.getHistoricalEstimations(transferStateChangeEvent.getTransferId());
    }
}
