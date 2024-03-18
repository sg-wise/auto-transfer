package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn;

import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.autotransfer.transferestimates.service.TransferService;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service;
import com.transferwise.autotransfer.transferestimates.tasks.processor.IScheduleEstimateValidationProcessor;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient;
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto;
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2;
import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.ZonedDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1ScheduleEstimateValidationProcessor implements IScheduleEstimateValidationProcessor {
    private final JpnType1Service jpnType1Service;
    private final TransferService transferService;
    private final JapanVerificationServiceClientV2 japanVerificationServiceClientV2;
    private final DeliveryEstimatorClient deliveryEstimatorClient;


    @Override
    public boolean schedulesEstimateValidation(TransferStateChangeEvent event) {
        if (!transferService.isTransferStateChangingTo(event, RequestStateName.RECEIVED)) {
            return false;
        }

        return jpnType1Service.isJpnType1Event(event);
    }

    @Override
    public ScheduleEstimateValidationDto getTimeToRunEstimateValidation(TransferStateChangeEvent transferStateChangeEvent) {
        log.info("[JpnType1ScheduleEstimateValidationProcessor] Getting time to run estimate validation, transfer id #{}",
            transferStateChangeEvent.getTransferId());
        List<HistoricalEstimationDto> historicalEstimatesForTransfer = fetchHistoricalEstimates(transferStateChangeEvent);
        ScheduleEstimateValidationDto scheduleEstimateValidationDto =
            processHistoricalEstimatesAndGetScheduleTime(historicalEstimatesForTransfer, transferStateChangeEvent);
        log.info("[JpnType1ScheduleEstimateValidationProcessor] Calculated time to process estimate validation for transfer #{} - {}",
            transferStateChangeEvent.getTransferId(), scheduleEstimateValidationDto);
        persistDetailsInJvs(scheduleEstimateValidationDto, transferStateChangeEvent);
        return scheduleEstimateValidationDto;
    }

    @Override
    public EstimateValidationTaskSubType getValidationTaskSubtype() {
        return EstimateValidationTaskSubType.JAPAN_TYPE_1;
    }

    private void persistDetailsInJvs(ScheduleEstimateValidationDto scheduleEstimateValidationDto,
                                     TransferStateChangeEvent transferStateChangeEvent) {
        //TODO Call JVS API to save the details. (separate PR)
    }

    private ScheduleEstimateValidationDto processHistoricalEstimatesAndGetScheduleTime(List<HistoricalEstimationDto> historicalEstimatesForTransfer,
                                                                                       TransferStateChangeEvent transferStateChangeEvent) {
        //TODO Add logic to process and get the time for scheduling validation. (separate PR)
        return ScheduleEstimateValidationDto.builder()
            .estimatedTime(ZonedDateTime.now(ClockHolder.getClock()))
            .taskSubType(getValidationTaskSubtype())
            .build();
    }

    private List<HistoricalEstimationDto> fetchHistoricalEstimates(TransferStateChangeEvent transferStateChangeEvent) {
        log.info("[JpnType1ScheduleEstimateValidationProcessor] Fetching historical estimates for transfer: #{}",
            transferStateChangeEvent.getTransferId());
        return deliveryEstimatorClient.getHistoricalEstimations(transferStateChangeEvent.getTransferId());
    }
}
