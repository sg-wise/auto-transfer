package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn;

import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.autotransfer.transferestimates.exception.TransferEstimatesProcessingException;
import com.transferwise.autotransfer.transferestimates.exception.jpn.JpnType1ProcessingException;
import com.transferwise.autotransfer.transferestimates.service.EstimatorClientException;
import com.transferwise.autotransfer.transferestimates.service.EstimatorService;
import com.transferwise.autotransfer.transferestimates.service.TransferService;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1ShadowService;
import com.transferwise.autotransfer.transferestimates.tasks.handler.ScheduleEstimateValidationTaskConfig;
import com.transferwise.autotransfer.transferestimates.tasks.processor.IScheduleEstimateValidationProcessor;
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto;
import com.transferwise.japan.type1.interfaces.shadow.JpnType1ShadowTransfersDto;
import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import io.micrometer.core.instrument.MeterRegistry;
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

import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.LIQUIDITY_ISSUES_COMPONENT;
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.LIQUIDITY_SHORTAGE_COMPONENT_TYPE;
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.UNPLANNED_LIQUIDITY_ISSUES_COMPONENT;
import static com.transferwise.autotransfer.transferestimates.TransferEstimateUtils.JPN_TYPE1_PREFIX;
import static com.transferwise.autotransfer.transferestimates.service.EstimatorService.getHistoricalEstimationForReceivedState;
import static com.transferwise.autotransfer.transferestimates.service.EstimatorService.getPayinMethod;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1ScheduleEstimateValidationProcessor implements IScheduleEstimateValidationProcessor {
    private final JpnType1Service jpnType1Service;
    private final TransferService transferService;
    private final JpnType1ShadowService jpnType1ShadowService;
    private final EstimatorService estimatorService;
    private final MeterRegistry meterRegistry;

    private static final List<String> TRANSFER_STATES_FOR_PROCESSING_HISTORICAL_ESTIMATIONS =
        List.of(RequestStateName.RECEIVED.name(), RequestStateName.NEW.name());

    private static final List<String> PROBLEMATIC_MATCHED_ESTIMATION_COMPONENT_TYPES =
        List.of(UNPLANNED_LIQUIDITY_ISSUES_COMPONENT.name(), LIQUIDITY_ISSUES_COMPONENT.name(), LIQUIDITY_SHORTAGE_COMPONENT_TYPE.name());


    @Override
    public boolean schedulesEstimateValidation(TransferStateChangeEvent event) {
        if (!transferService.isTransferStateChangingTo(event, RequestStateName.RECEIVED)) {
            return false;
        }

        if (jpnType1Service.isTransferCreatedBeforeRollout(event.getTransferSnapshot())) {
            log.info("Skipping processing the event since the transfer is created before rollout date. Transfer ID: #{}", event.getTransferId());
            return false;
        }

        if (!jpnType1Service.isEventSupportedForJpnType1(event)) {
            return false;
        }

        //TODO Add test cases for validating this.
        return (jpnType1Service.isJpnType1EstimateValidationLive() && jpnType1Service.isJpnType1Event(event)) ||
            (jpnType1Service.isJpnType1EstimateRunningInShadowOrLiveMode() && jpnType1Service.isJpnType1OrType2Event(event));
    }

    @Override
    public ScheduleEstimateValidationDto getTimeToRunEstimateValidation(TransferStateChangeEvent transferStateChangeEvent,
                                                                        long processingTriesCount) {
        try {
            if (jpnType1Service.isJpnType1Event(transferStateChangeEvent)) {
                meterRegistry.counter(JPN_TYPE1_PREFIX + "transfer")
                    .increment();
            }

            log.info("[JpnType1ScheduleEstimateValidationProcessor] Getting time to run estimate validation, transfer id #{}, and isType1: {}",
                transferStateChangeEvent.getTransferId(), jpnType1Service.isJpnType1Event(transferStateChangeEvent));
            List<HistoricalEstimationDto> historicalEstimationsForTransfer = estimatorService.fetchHistoricalEstimates(transferStateChangeEvent);

            //Remove when cleaning up shadow mode run.
            if (jpnType1Service.isJpnType1EstimateRunningInShadowOrLiveMode()) {
                //Populate shadow transfer data. estimation component, delivery time at new/received states on the basis of payin method selected.
                jpnType1ShadowService.prepareAndPopulateTransferEstimatesInReceivedStateForShadowMode(transferStateChangeEvent,
                    historicalEstimationsForTransfer, processingTriesCount);
            }

            ScheduleEstimateValidationDto scheduleEstimateValidationDto =
                processHistoricalEstimatesAndGetScheduleTime(historicalEstimationsForTransfer, transferStateChangeEvent);
            log.info("[JpnType1ScheduleEstimateValidationProcessor] Calculated time to process estimate validation for transfer #{} - {}",
                transferStateChangeEvent.getTransferId(), scheduleEstimateValidationDto);
            jpnType1Service.saveType1Transfer(transferStateChangeEvent, scheduleEstimateValidationDto);

            //Remove when cleaning up shadow mode run.
            if (jpnType1Service.isJpnType1EstimateRunningInShadowOrLiveMode()) {
                jpnType1ShadowService.populatePromisedDeliveryTimeForShadowModeInJvs(transferStateChangeEvent, scheduleEstimateValidationDto);
            }

            return scheduleEstimateValidationDto;
        } catch (JpnType1ProcessingException | EstimatorClientException | TransferEstimatesProcessingException ex) {
            if (processingTriesCount >= ScheduleEstimateValidationTaskConfig.MAX_PROCESSING_TRIES) {
                log.error(String.format("[ERROR] Failed to process schedule estimation task for transfer %d and try count: %d",
                    transferStateChangeEvent.getTransferId(), processingTriesCount), ex);
            } else {
                log.warn(String.format("[WARNING] Failed to process schedule estimation task for transfer %d and try count: %d",
                    transferStateChangeEvent.getTransferId(), processingTriesCount), ex);
            }
            throw new TransferEstimatesProcessingException(
                "Unable to process scheduling event for transfer " + transferStateChangeEvent.getTransferId() + ", retrying.");
        }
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
            .filter(historicalEstimationDto -> historicalEstimationDto.getMatchedComponentType() != null)
            .anyMatch(historicalEstimationDto -> PROBLEMATIC_MATCHED_ESTIMATION_COMPONENT_TYPES.contains(
                historicalEstimationDto.getMatchedComponentType()));

        return containsProblematicComponentTypes ? RequestStateName.NEW : RequestStateName.RECEIVED;
    }

    private ZonedDateTime calculateEstimatedDeliveryTime(TransferStateChangeEvent transferStateChangeEvent,
                                                         RequestStateName applicableTransferStateForEstimation,
                                                         List<HistoricalEstimationDto> historicalEstimationsForNewAndReceivedStates) {

        HistoricalEstimationDto historicalEstimationDtoForNewState = null;
        try {
            historicalEstimationDtoForNewState =
                findFirstHistoricalEstimateForGivenState(historicalEstimationsForNewAndReceivedStates, RequestStateName.NEW);
        } catch (JpnType1ProcessingException ex) {
            log.warn(String.format("Error while fetching historical estimates for NEW state, falling back using RECEIVED estimates #%s",
                transferStateChangeEvent.getTransferId()), ex);
        }

        HistoricalEstimationDto historicalEstimationDtoForReceivedState =
            findFirstHistoricalEstimateForGivenState(historicalEstimationsForNewAndReceivedStates, RequestStateName.RECEIVED);

        //Remove when cleaning up shadow mode run.
        //Updating the historical estimates in case of type 2 event (when shadow/live mode is running)
        if (jpnType1Service.isJpnType1EstimateRunningInShadowOrLiveMode() && !jpnType1Service.isJpnType1Event(transferStateChangeEvent)) {

            JpnType1ShadowTransfersDto jpnType1ShadowTransfersDto =
                jpnType1ShadowService.findJpnType1ShadowTransferByTransferId(transferStateChangeEvent.getTransferId());

            if (jpnType1ShadowTransfersDto.getEstimationComponentAtNewState() != null) {
                try {
                    historicalEstimationDtoForNewState = jpnType1ShadowService.convertEstimationDtoToHistoricalEstimate(transferStateChangeEvent,
                        jpnType1ShadowTransfersDto.getEstimationComponentAtNewState(), historicalEstimationDtoForNewState);
                } catch (JpnType1ProcessingException ex) {
                    log.warn("Unable to fetch historical estimates for NEW state for transfer: {}, payin method: {}", transferStateChangeEvent.getTransferId(), historicalEstimationDtoForNewState.getPayinChannel());
                    historicalEstimationDtoForNewState = null;
                }
            } else {
                //Explicitly setting it as null for Type 2 transfers.
                historicalEstimationDtoForNewState = null;
            }

            historicalEstimationDtoForReceivedState = jpnType1ShadowService.convertEstimationDtoToHistoricalEstimate(transferStateChangeEvent,
                jpnType1ShadowTransfersDto.getEstimationComponentAtReceivedState(), historicalEstimationDtoForReceivedState);
        }

        if (historicalEstimationDtoForNewState == null) {
            log.info("Estimated time in new state is null, using received estimates for transfer {}", transferStateChangeEvent.getTransferId());
            return ZonedDateTime.ofInstant(historicalEstimationDtoForReceivedState.getEstimatedDeliveredTime(), ZoneId.systemDefault());
        }

        if (RequestStateName.NEW == applicableTransferStateForEstimation) {
            Duration estimationFromReceivedToDelivered = Duration.between(historicalEstimationDtoForNewState.getEstimatedReceivedTime(),
                historicalEstimationDtoForNewState.getEstimatedDeliveredTime());
            Instant estimatedDeliveryTime = transferStateChangeEvent.getEventTime()
                .toInstant()
                .plusMillis(estimationFromReceivedToDelivered.toMillis());
            log.info("Calculating estimated delivery time for transfer: #{} (using NEW estimates): {} ({})", transferStateChangeEvent.getTransferId(),
                transferStateChangeEvent.getEventTime(), estimationFromReceivedToDelivered);
            return ZonedDateTime.ofInstant(estimatedDeliveryTime, ZoneId.systemDefault());
        }

        Duration estimationFromReceivedToRfc =
            Duration.between(historicalEstimationDtoForNewState.getEstimatedReceivedTime(), historicalEstimationDtoForNewState.getEstimatedRfcTime());
        Instant estimatedDeliveredTimeUsingNewState  = historicalEstimationDtoForNewState.getEstimatedDeliveredTime();

        Duration estimationFromRfcToDelivered = Duration.between(historicalEstimationDtoForReceivedState.getEstimatedRfcTime(),
            historicalEstimationDtoForReceivedState.getEstimatedDeliveredTime());

        log.info("Calculating estimated delivery time transfer: #{} (using received estimates): {} ({}, {})",
            transferStateChangeEvent.getTransferId(), transferStateChangeEvent.getEventTime(), estimationFromReceivedToRfc,
            estimationFromRfcToDelivered);

        Instant estimatedDeliveryTimeUsingReceivedState = transferStateChangeEvent.getEventTime()
            .toInstant()
            .plusMillis(estimationFromReceivedToRfc.toMillis())
            .plusMillis(estimationFromRfcToDelivered.toMillis());

        Instant estimatedDeliveryTime = estimatedDeliveredTimeUsingNewState.isAfter(estimatedDeliveryTimeUsingReceivedState)
            ? estimatedDeliveredTimeUsingNewState : estimatedDeliveryTimeUsingReceivedState;
        return ZonedDateTime.ofInstant(estimatedDeliveryTime, ZoneId.systemDefault());

    }

    private static HistoricalEstimationDto findFirstHistoricalEstimateForGivenState(List<HistoricalEstimationDto> historicalEstimationsForNewAndReceivedStates,
                                                                                    RequestStateName transferState) {
        return historicalEstimationsForNewAndReceivedStates.stream()
            .filter(historicalEstimationDto -> transferState.name()
                .equals(historicalEstimationDto.getCurrentState()))
            .findFirst()
            .orElseThrow(() -> new JpnType1ProcessingException("Can't find historical estimation for " + transferState + " state."));
    }

    private List<HistoricalEstimationDto> findHistoricalEstimationsForPayinMethodUsed(List<HistoricalEstimationDto> historicalEstimationsForTransfer) {
        HistoricalEstimationDto receivedEstimates = getHistoricalEstimationForReceivedState(historicalEstimationsForTransfer);

        return historicalEstimationsForTransfer.stream()
            .filter(historicalEstimationDto -> getPayinMethod(receivedEstimates).equals(getPayinMethod(historicalEstimationDto)))
            .collect(Collectors.toList());
    }


}
