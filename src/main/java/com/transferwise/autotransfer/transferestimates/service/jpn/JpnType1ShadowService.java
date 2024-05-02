package com.transferwise.autotransfer.transferestimates.service.jpn;

import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.exception.jpn.JpnType1ProcessingException;
import com.transferwise.autotransfer.transferestimates.service.EstimatorService;
import com.transferwise.autotransfer.transferestimates.tasks.handler.ScheduleEstimateValidationTaskConfig;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.deliveryestimator.api.PayoutChannel;
import com.transferwise.deliveryestimator.api.TransferState;
import com.transferwise.deliveryestimator.api.request.CalculationRequest;
import com.transferwise.deliveryestimator.api.response.EstimateWithDelay;
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.japan.apiutils.ApiResponse;
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus;
import com.transferwise.japan.type1.interfaces.shadow.EstimationComponentDto;
import com.transferwise.japan.type1.interfaces.shadow.EstimationsDto;
import com.transferwise.japan.type1.interfaces.shadow.FilterType1ShadowTransferRequestDto;
import com.transferwise.japan.type1.interfaces.shadow.JpnType1ShadowTransfersDto;
import com.transferwise.japan.type1.interfaces.shadow.SaveOrUpdateType1ShadowTransfersRequestDto;
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;
import ee.tw.rate.core.RateException;
import ee.tw.rate.core.SimpleRate;
import ee.tw.rate.core.SimpleRateClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.transferwise.autotransfer.transferestimates.service.EstimatorService.getHistoricalEstimationForReceivedState;
import static com.transferwise.autotransfer.transferestimates.service.EstimatorService.getPayinMethod;
import static com.transferwise.autotransfer.transferestimates.service.EstimatorService.getPayoutChannel;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1ShadowService {
    private final SimpleRateClient simpleRateClient;
    private final JapanVerificationServiceClientV2 japanVerificationServiceClientV2;
    private final JpnType1Service jpnType1Service;
    private final EstimatorService estimatorService;
    private final ISystemOptionService systemOptionService;

    public static final BigDecimal JPN_TYPE1_ALLOWED_AMOUNT_FOR_ESTIMATES = BigDecimal.valueOf(10_000_000);

    public BigDecimal getSourceAmountForType1TransferInCurrency(TransferDto transferDto,
                                                                SiteCurrency sourceCurrency) {
        try {
            SimpleRate rate = simpleRateClient.getRate(SiteCurrency.JPY, sourceCurrency);
            log.info("[JpnType1ShadowService] Conversion rate for transfer #{} from JPY to {} is: {}", transferDto.getId(), sourceCurrency,
                rate.getValue());
            return JPN_TYPE1_ALLOWED_AMOUNT_FOR_ESTIMATES.multiply(BigDecimal.valueOf(rate.getValue()));
        } catch (RateException e) {
            log.error("[JpnType1ShadowService] Unable to fetch conversion rate from JPY to {}", sourceCurrency.getAlpha3Code(), e);
            throw new RuntimeException(e);
        }
    }

    private BigDecimal convertAmount(BigDecimal amount,
                                     SiteCurrency sourceCurrency,
                                     SiteCurrency targetCurrency) {
        try {
            SimpleRate rate = simpleRateClient.getRate(sourceCurrency, targetCurrency);
            log.info("[JpnType1ShadowService] Conversion rate from {} to {} is: {}", sourceCurrency, targetCurrency, rate.getValue());
            return amount.multiply(BigDecimal.valueOf(rate.getValue()));
        } catch (RateException e) {
            log.error("[JpnType1ShadowService] Unable to fetch conversion rate from {} to {}", sourceCurrency.getAlpha3Code(),
                targetCurrency.getAlpha3Code(), e);
            throw new RuntimeException(e);
        }
    }

    public CalculationRequest prepareCalculationRequestForType1Transfer(TransferDto transferDto,
                                                                        TransferStateChangeEvent event,
                                                                        BigDecimal transferAmountForType1Transfer,
                                                                        String quoteId,
                                                                        String payinMethod,
                                                                        String payoutChannel) {
        Instant currentTime = Instant.now(ClockHolder.getClock());
        CalculationRequest request = CalculationRequest.builder()
            .quoteId(quoteId)
            .calculationRequestId(payinMethod)
            .payinChannel(payinMethod)
            .payoutChannel(PayoutChannel.valueOf(payoutChannel))
            .sourceAmount(transferAmountForType1Transfer.doubleValue())
            //Converting and setting the target amount, since estimator expects both amounts to be present.
            .targetAmount(convertAmount(transferAmountForType1Transfer, SiteCurrency.valueOf(transferDto.getSourceCurrency()),
                SiteCurrency.valueOf(transferDto.getTargetCurrency())).doubleValue())
            .sourceCurrency(SiteCurrency.valueOf(transferDto.getSourceCurrency()))
            .targetCurrency(SiteCurrency.valueOf(transferDto.getTargetCurrency()))
            .userId(transferDto.getUserId())
            .profileId(transferDto.getProfileId())
            .transferState(TransferState.valueOf(event.getNewState()))
            .currentStateTime(Date.from(currentTime))
            .recipientId(transferDto.getTargetRecipientId())
            .build();

        if (systemOptionService.getBooleanValue("JPN_TYPE_1_INCLUDE_TRANSFER_ID_PAYOUT_CHANNEL_FOR_ESTIMATION", false)) {
            log.info("[JPN_TYPE_1] transfer id #{} was added for profile id #{}", transferDto.getId(), transferDto.getProfileId());
            request.setTransferId(transferDto.getId());
        }

        return request;
    }

    public EstimationComponentDto prepareEstimationComponentFromCalculationRequestAndEstimations(Set<CalculationRequest> calculationRequests,
                                                                                                 Map<String, EstimateWithDelay> estimatesMap) {
        Map<String, EstimationsDto> payinMethodToEstimationMap = new HashMap<>();
        calculationRequests.forEach(calculationRequest -> {
            if (!estimatesMap.containsKey(calculationRequest.getCalculationRequestId())) {
                log.warn("Estimation not found for payin channel: {}", calculationRequest.getPayinChannel());
                return;
            }

            EstimateWithDelay estimateWithDelay = estimatesMap.get(calculationRequest.getCalculationRequestId());
            payinMethodToEstimationMap.put(calculationRequest.getCalculationRequestId(), EstimationsDto.builder()
                .estimatedReceivedTime(toZonedDateTime(estimateWithDelay.getEstimates()
                    .getEstimatedReceiveDate()))
                .estimatedRfcTime(toZonedDateTime(estimateWithDelay.getEstimates()
                    .getEstimatedReadyForConversionDate()))
                .estimatedMatchedTime(toZonedDateTime(estimateWithDelay.getEstimates()
                    .getEstimatedMatchDate()))
                .estimatedTransferredTime(toZonedDateTime(estimateWithDelay.getEstimates()
                    .getEstimatedTransferDate()))
                .estimatedDeliveredTime(toZonedDateTime(estimateWithDelay.getEstimates()
                    .getEstimatedDeliveryDate()))
                .build());
        });

        return EstimationComponentDto.builder()
            .payinMethodToEstimationsPayload(payinMethodToEstimationMap)
            .build();
    }

    public JpnType1ShadowTransfersDto updateJpnType1ShadowTransfer(TransferStateChangeEvent event,
                                                                   SaveOrUpdateType1ShadowTransfersRequestDto saveOrUpdateType1ShadowTransfersRequestDto) {
        return updateJpnType1ShadowTransfer(event.getTransferSnapshot()
            .getProfileId(), event.getTransferId(), saveOrUpdateType1ShadowTransfersRequestDto);
    }

    public JpnType1ShadowTransfersDto updateJpnType1ShadowTransfer(long profileId,
                                                                   long transferId,
                                                                   SaveOrUpdateType1ShadowTransfersRequestDto saveOrUpdateType1ShadowTransfersRequestDto) {
        log.info("[updateJpnType1ShadowTransfer] Updating type 1 shadow transfer in JVS. Profile ID: {}, transfer ID: {}, dto: {}", profileId,
            transferId, saveOrUpdateType1ShadowTransfersRequestDto);

        ApiResponse<JpnType1ShadowTransfersDto> response =
            japanVerificationServiceClientV2.saveOrUpdateJpnType1ShadowTransfer(profileId, transferId, saveOrUpdateType1ShadowTransfersRequestDto)
                .block();

        if (response != null && response.getData() != null) {
            JpnType1ShadowTransfersDto jpnType1ShadowTransfersDto = response.getData();
            log.info("Updated Jpn shadow transfer for profile: {}, transfer: {}", jpnType1ShadowTransfersDto.getUserProfileId(),
                jpnType1ShadowTransfersDto.getTransferId());
            return response.getData();
        }

        if (response != null) {
            log.warn("Unable to update type 1 shadow transfer for transferID: #{}, data {}, error {}", transferId, response.getData(),
                response.getError());
        }

        throw new JpnType1ProcessingException("Unable to update type 1 shadow transfers for transfer " + transferId);
    }

    public JpnType1ShadowTransfersDto findJpnType1ShadowTransferByTransferId(long transferId) {
        ApiResponse<List<JpnType1ShadowTransfersDto>> response = japanVerificationServiceClientV2.filterType1ShadowTransfers(
                FilterType1ShadowTransferRequestDto.builder()
                    .transferId(transferId)
                    .build())
            .block();

        if (response != null && response.getData() != null) {
            List<JpnType1ShadowTransfersDto> jpnType1ShadowTransfers = response.getData();
            if (!CollectionUtils.isEmpty(jpnType1ShadowTransfers)) {
                log.info("[findJpnType1ShadowTransferByTransferId] Found {} type 1 shadow transfers for transfer id: #{}",
                    jpnType1ShadowTransfers.size(), transferId);
                return jpnType1ShadowTransfers.get(0);
            }
        }

        if (response != null) {
            log.warn("Unable to fetch type 1 shadow transfer for transferID: #{}, data {}, error {}", transferId, response.getData(),
                response.getError());
        }

        throw new JpnType1ProcessingException("Unable to fetch type 1 shadow transfers for transfer " + transferId);
    }

    public void populatePromisedDeliveryTimeForShadowModeInJvs(TransferStateChangeEvent transferStateChangeEvent,
                                                               ScheduleEstimateValidationDto scheduleEstimateValidationDto) {
        log.info("[populatePromisedDeliveryTimeInJvs] Updating promised delivery time as {} for transfer #{}",
            scheduleEstimateValidationDto.getEstimatedTime(), transferStateChangeEvent.getTransferId());
        SaveOrUpdateType1ShadowTransfersRequestDto saveOrUpdateType1ShadowTransfersRequestDto = SaveOrUpdateType1ShadowTransfersRequestDto.builder()
            .promisedDeliveryTime(scheduleEstimateValidationDto.getEstimatedTime())
            .type1ShadowTransferState(JpnType1TransferStatus.TRANSFER_CREATED)
            .build();
        updateJpnType1ShadowTransfer(transferStateChangeEvent, saveOrUpdateType1ShadowTransfersRequestDto);
    }

    public void prepareAndPopulateTransferEstimatesInReceivedStateForShadowMode(TransferStateChangeEvent transferStateChangeEvent,
                                                                                List<HistoricalEstimationDto> historicalEstimationsForTransfer,
                                                                                long processingTriesCount) {

        TransferDto transferDto = transferStateChangeEvent.getTransferSnapshot();
        HistoricalEstimationDto receivedEstimates = getHistoricalEstimationForReceivedState(historicalEstimationsForTransfer);
        log.info("Found historical estimates for transfer {}, pay-in method {}.", transferDto.getId(), receivedEstimates.getPayinChannel());
        JpnType1ShadowTransfersDto existingShadowTransfer = null;
        try {
            existingShadowTransfer = findJpnType1ShadowTransferByTransferId(transferStateChangeEvent.getTransferId());
        } catch (JpnType1ProcessingException ex) {

            if (processingTriesCount < ScheduleEstimateValidationTaskConfig.MAX_PROCESSING_TRIES) {
                throw ex;
            }

            log.warn(String.format("Error while fetching the shadow transfer, falling back to creating a new shadow transfer for #%s",
                transferDto.getId()), ex);
            existingShadowTransfer = JpnType1ShadowTransfersDto.builder()
                .transferId(transferDto.getId())
                .userProfileId(transferDto.getProfileId())
                .build();
        }


        if (jpnType1Service.isJpnType1Event(transferStateChangeEvent)) {
            log.info("Preparing shadow transfer details for type 1 transfer: {}", transferDto.getId());
            populateDetailsForType1TransfersInReceivedStateInJvs(transferStateChangeEvent, receivedEstimates, existingShadowTransfer);
            return;
        }

        log.info("Preparing shadow transfer details for type 2 transfer: {}", transferDto.getId());
        prepareAndPopulateDetailsForType2TransfersInReceivedStateInJvs(transferStateChangeEvent, transferDto, receivedEstimates,
            existingShadowTransfer);
    }

    private void populateDetailsForType1TransfersInReceivedStateInJvs(TransferStateChangeEvent event,
                                                                      HistoricalEstimationDto receivedEstimates,
                                                                      JpnType1ShadowTransfersDto existingShadowTransfer) {

        SaveOrUpdateType1ShadowTransfersRequestDto.SaveOrUpdateType1ShadowTransfersRequestDtoBuilder updateRequestBuilder =
            SaveOrUpdateType1ShadowTransfersRequestDto.builder()
                .type1ShadowTransferState(JpnType1TransferStatus.TRANSFER_CREATED);

        EstimationComponentDto estimationComponentAtReceivedState = EstimationComponentDto.builder()
            .payinMethodToEstimationsPayload(Map.of(getPayinMethod(receivedEstimates), convertHistoricalEstimatesToEstimationDto(receivedEstimates)))
            .build();

        updateRequestBuilder.estimationComponentAtReceivedState(estimationComponentAtReceivedState);
        updateRequestBuilder.deliveryTimeAtReceivedState(estimationComponentAtReceivedState.getPayinMethodToEstimationsPayload()
            .get(getPayinMethod(receivedEstimates))
            .getEstimatedDeliveredTime());

        if (existingShadowTransfer.getEstimationComponentAtNewState() != null) {
            updateRequestBuilder.deliveryTimeAtNewState(existingShadowTransfer.getEstimationComponentAtNewState()
                .getPayinMethodToEstimationsPayload()
                .get(getPayinMethod(receivedEstimates))
                .getEstimatedDeliveredTime());
        }

        updateJpnType1ShadowTransfer(event, updateRequestBuilder.build());
    }

    private void prepareAndPopulateDetailsForType2TransfersInReceivedStateInJvs(TransferStateChangeEvent transferStateChangeEvent,
                                                                                TransferDto transferDto,
                                                                                HistoricalEstimationDto receivedEstimates,
                                                                                JpnType1ShadowTransfersDto existingShadowTransfer) {
        CalculationRequest calculationRequest = prepareCalculationRequestForType1Transfer(transferDto, transferStateChangeEvent,
            getSourceAmountForType1TransferInCurrency(transferDto, SiteCurrency.valueOf(transferDto.getSourceCurrency())),
            estimatorService.getQuoteIdForCalculatingEstimates(transferDto), getPayinMethod(receivedEstimates), getPayoutChannel(receivedEstimates));

        Map<String, EstimateWithDelay> estimates = estimatorService.calculateEstimatesWithDelay(transferDto.getId(), Set.of(calculationRequest));
        log.info("[JpnType1NewTransferEstimationProcessor] Estimator response {} for transfer #{}. ", estimates, transferDto.getId());

        populateDetailsForType2TransfersInReceivedStateInJvs(transferStateChangeEvent, Set.of(calculationRequest), estimates,
            getPayinMethod(receivedEstimates), existingShadowTransfer);
    }

    private void populateDetailsForType2TransfersInReceivedStateInJvs(TransferStateChangeEvent event,
                                                                      Set<CalculationRequest> calculationRequests,
                                                                      Map<String, EstimateWithDelay> estimatesMap,
                                                                      String payinChannel,
                                                                      JpnType1ShadowTransfersDto existingShadowTransfer) {

        SaveOrUpdateType1ShadowTransfersRequestDto.SaveOrUpdateType1ShadowTransfersRequestDtoBuilder updateRequestBuilder =
            SaveOrUpdateType1ShadowTransfersRequestDto.builder()
                .type1ShadowTransferState(JpnType1TransferStatus.TRANSFER_CREATED);

        EstimationComponentDto estimationComponentAtReceivedState =
            prepareEstimationComponentFromCalculationRequestAndEstimations(calculationRequests, estimatesMap);

        updateRequestBuilder.estimationComponentAtReceivedState(estimationComponentAtReceivedState);
        updateRequestBuilder.deliveryTimeAtReceivedState(estimationComponentAtReceivedState.getPayinMethodToEstimationsPayload()
            .get(payinChannel)
            .getEstimatedDeliveredTime());
        if (existingShadowTransfer.getEstimationComponentAtNewState() != null) {
            if (existingShadowTransfer.getEstimationComponentAtNewState().getPayinMethodToEstimationsPayload().containsKey(payinChannel)) {
                updateRequestBuilder.deliveryTimeAtNewState(existingShadowTransfer.getEstimationComponentAtNewState()
                    .getPayinMethodToEstimationsPayload()
                    .get(payinChannel)
                    .getEstimatedDeliveredTime());
            } else {
                log.warn("Payin channel not found in NEW state estimates. Transfer: {}, expected pay-in-channel: {}", event.getTransferId(), payinChannel);
            }
        }

        updateJpnType1ShadowTransfer(event, updateRequestBuilder.build());
    }

    public HistoricalEstimationDto convertEstimationDtoToHistoricalEstimate(TransferStateChangeEvent event,
                                                                            EstimationComponentDto estimationComponent,
                                                                            HistoricalEstimationDto historicalEstimationDto) {
        String payinMethod = getPayinMethod(historicalEstimationDto);
        if (estimationComponent != null && estimationComponent.getPayinMethodToEstimationsPayload() != null &&
            estimationComponent.getPayinMethodToEstimationsPayload()
                .containsKey(payinMethod)) {
            EstimationsDto estimationDto = estimationComponent.getPayinMethodToEstimationsPayload()
                .get(payinMethod);
            return HistoricalEstimationDto.builder()
                .estimatedReceivedTime(zonedDateTimeToInstant(estimationDto.getEstimatedReceivedTime()))
                .estimatedRfcTime(zonedDateTimeToInstant(estimationDto.getEstimatedRfcTime()))
                .estimatedMatchedTime(zonedDateTimeToInstant(estimationDto.getEstimatedMatchedTime()))
                .estimatedTransferredTime(zonedDateTimeToInstant(estimationDto.getEstimatedTransferredTime()))
                .estimatedDeliveredTime(zonedDateTimeToInstant(estimationDto.getEstimatedDeliveredTime()))
                .build();
        }

        throw new JpnType1ProcessingException("Unable to fetch historical estimates from shadow transfers. Transfer ID: " + event.getTransferId());
    }

    private EstimationsDto convertHistoricalEstimatesToEstimationDto(HistoricalEstimationDto receivedEstimates) {
        return EstimationsDto.builder()
            .estimatedReceivedTime(toZonedDateTime(receivedEstimates.getEstimatedReceivedTime()))
            .estimatedRfcTime(toZonedDateTime(receivedEstimates.getEstimatedRfcTime()))
            .estimatedMatchedTime(toZonedDateTime(receivedEstimates.getEstimatedMatchedTime()))
            .estimatedTransferredTime(toZonedDateTime(receivedEstimates.getEstimatedTransferredTime()))
            .estimatedDeliveredTime(toZonedDateTime(receivedEstimates.getEstimatedDeliveredTime()))
            .build();
    }

    private Instant zonedDateTimeToInstant(ZonedDateTime estimatedReceivedTime) {
        if (estimatedReceivedTime == null) {
            return null;
        }
        return estimatedReceivedTime.toInstant();
    }

    private ZonedDateTime toZonedDateTime(Date date) {
        if (date == null) {
            return null;
        }
        return ZonedDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    private ZonedDateTime toZonedDateTime(Instant instant) {
        if (instant == null) {
            return null;
        }
        return ZonedDateTime.ofInstant(instant, ZoneId.systemDefault());
    }

}
