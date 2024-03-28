package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn;

import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.autotransfer.transferestimates.service.TransferService;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service;
import com.transferwise.autotransfer.transferestimates.tasks.processor.IScheduleEstimateValidationProcessor;
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient;
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto;
import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.EstimationTrigger.STATE_CHANGE_RECEIVED;
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.LIQUIDITY_SHORTAGE;
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.PLANNED_LIQUIDITY_DELAY;
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.UNPLANNED_LIQUIDITY_DELAY;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1ScheduleEstimateValidationProcessor implements IScheduleEstimateValidationProcessor {
    private final JpnType1Service jpnType1Service;
    private final TransferService transferService;
    private final DeliveryEstimatorClient deliveryEstimatorClient;

    private static final List<String> TRANSFER_STATES_FOR_PROCESSING_HISTORICAL_ESTIMATIONS =
        List.of(RequestStateName.RECEIVED.name(), RequestStateName.NEW.name());

    private static final List<String> PROBLEMATIC_MATCHED_ESTIMATION_COMPONENT_TYPES =
        List.of(UNPLANNED_LIQUIDITY_DELAY.name(), PLANNED_LIQUIDITY_DELAY.name(), LIQUIDITY_SHORTAGE.name());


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
        List<HistoricalEstimationDto> historicalEstimationsForTransfer = fetchHistoricalEstimates(transferStateChangeEvent);
        ScheduleEstimateValidationDto scheduleEstimateValidationDto =
            processHistoricalEstimatesAndGetScheduleTime(historicalEstimationsForTransfer, transferStateChangeEvent);
        log.info("[JpnType1ScheduleEstimateValidationProcessor] Calculated time to process estimate validation for transfer #{} - {}",
            transferStateChangeEvent.getTransferId(), scheduleEstimateValidationDto);
        jpnType1Service.saveType1Transfer(transferStateChangeEvent, scheduleEstimateValidationDto);
        return scheduleEstimateValidationDto;
    }

    @Override
    public EstimateValidationTaskSubType getValidationTaskSubtype() {
        return EstimateValidationTaskSubType.JAPAN_TYPE_1;
    }

    private ScheduleEstimateValidationDto processHistoricalEstimatesAndGetScheduleTime(List<HistoricalEstimationDto> historicalEstimatesForTransfer,
                                                                                       TransferStateChangeEvent transferStateChangeEvent) {

        List<HistoricalEstimationDto> historicalEstimationsForPayinMethodUsed =
            findHistoricalEstimationsForPayinMethodUsed(historicalEstimatesForTransfer);

        //Sort on the basis of calculation time.
        historicalEstimationsForPayinMethodUsed.sort(Comparator.comparing(HistoricalEstimationDto::getCalculationTime));

        List<HistoricalEstimationDto> historicalEstimationsForNewAndReceivedStates = historicalEstimationsForPayinMethodUsed.stream()
            .filter(
                historicalEstimationDto -> TRANSFER_STATES_FOR_PROCESSING_HISTORICAL_ESTIMATIONS.contains(historicalEstimationDto.getCurrentState()))
            .toList();

        RequestStateName applicableTransferStateForEstimation = getApplicableTransferStateForEstimation(historicalEstimationsForNewAndReceivedStates);

        ZonedDateTime estimatedDeliveryTime = calculateEstimatedDeliveryTime(transferStateChangeEvent, applicableTransferStateForEstimation,
            historicalEstimationsForNewAndReceivedStates);

        return ScheduleEstimateValidationDto.builder()
            .estimatedTime(estimatedDeliveryTime)
            .taskSubType(getValidationTaskSubtype())
            .build();
    }

    @NotNull
    private static RequestStateName getApplicableTransferStateForEstimation(List<HistoricalEstimationDto> historicalEstimationsForNewAndReceivedStates) {
        boolean containsProblematicComponentTypes = historicalEstimationsForNewAndReceivedStates.stream()
            .anyMatch(historicalEstimationDto -> PROBLEMATIC_MATCHED_ESTIMATION_COMPONENT_TYPES.contains(
                historicalEstimationDto.getMatchedComponentType()));

        return containsProblematicComponentTypes ? RequestStateName.NEW : RequestStateName.RECEIVED;
    }

    private ZonedDateTime calculateEstimatedDeliveryTime(TransferStateChangeEvent transferStateChangeEvent,
                                                         RequestStateName applicableTransferStateForEstimation,
                                                         List<HistoricalEstimationDto> historicalEstimationsForNewAndReceivedStates) {

        HistoricalEstimationDto historicalEstimationDtoForNewState = historicalEstimationsForNewAndReceivedStates.stream()
            .filter(historicalEstimationDto -> RequestStateName.NEW.name()
                .equals(historicalEstimationDto.getCurrentState()))
            .findFirst()
            .orElseThrow(() -> new RuntimeException("Can't find historical estimation for new state."));

        HistoricalEstimationDto historicalEstimationDtoForReceivedState = historicalEstimationsForNewAndReceivedStates.stream()
            .filter(historicalEstimationDto -> RequestStateName.RECEIVED.name()
                .equals(historicalEstimationDto.getCurrentState()))
            .findFirst()
            .orElseThrow(() -> new RuntimeException("Can't find historical estimation for received state."));

        if (RequestStateName.NEW == applicableTransferStateForEstimation) {
            return ZonedDateTime.ofInstant(historicalEstimationDtoForNewState.getEstimatedDeliveredTime(), ZoneId.systemDefault());
        }

        Duration estimationFromReceivedToRfc =
            Duration.between(historicalEstimationDtoForNewState.getEstimatedReceivedTime(), historicalEstimationDtoForNewState.getEstimatedRfcTime());
        Duration estimationFromRfcToDelivered = Duration.between(historicalEstimationDtoForReceivedState.getEstimatedRfcTime(),
            historicalEstimationDtoForReceivedState.getEstimatedDeliveredTime());

        log.info("Calculating estimated delivery time: {} ({}, {})", transferStateChangeEvent.getEventTime(), estimationFromReceivedToRfc,
            estimationFromRfcToDelivered);

        Instant estimatedDeliveryTime = transferStateChangeEvent.getEventTime()
            .toInstant()
            .plusMillis(estimationFromReceivedToRfc.toMillis())
            .plusMillis(estimationFromRfcToDelivered.toMillis());

        return ZonedDateTime.ofInstant(estimatedDeliveryTime, ZoneId.systemDefault());

    }

    private List<HistoricalEstimationDto> findHistoricalEstimationsForPayinMethodUsed(List<HistoricalEstimationDto> historicalEstimationsForTransfer) {
        HistoricalEstimationDto receivedEstimates = historicalEstimationsForTransfer.stream()
            .filter(historicalEstimationDto -> STATE_CHANGE_RECEIVED.name()
                .equals(historicalEstimationDto.getTrigger()))
            .findFirst()
            .orElseThrow(() -> new RuntimeException("Can't find historical estimation for received state."));

        return historicalEstimationsForTransfer.stream()
            .filter(historicalEstimationDto -> receivedEstimates.getPayinChannel()
                .equals(historicalEstimationDto.getPayinChannel()))
            .collect(Collectors.toList());
    }

    private List<HistoricalEstimationDto> fetchHistoricalEstimates(TransferStateChangeEvent transferStateChangeEvent) {
        log.info("[JpnType1ScheduleEstimateValidationProcessor] Fetching historical estimates for transfer: #{}",
            transferStateChangeEvent.getTransferId());
        return deliveryEstimatorClient.getHistoricalEstimations(transferStateChangeEvent.getTransferId());
    }
}
