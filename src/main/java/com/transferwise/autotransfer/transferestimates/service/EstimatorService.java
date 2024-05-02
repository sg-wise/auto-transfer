package com.transferwise.autotransfer.transferestimates.service;

import com.transferwise.autotransfer.transferestimates.exception.TransferEstimatesProcessingException;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient;
import com.transferwise.deliveryestimator.api.request.CalculationRequest;
import com.transferwise.deliveryestimator.api.response.EstimateWithDelay;
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.EstimationTrigger.STATE_CHANGE_RECEIVED;

@Service
@RequiredArgsConstructor
@Slf4j
public class EstimatorService {

    private final DeliveryEstimatorClient deliveryEstimatorClient;
    private final ISystemOptionService systemOptionService;

    public List<HistoricalEstimationDto> fetchHistoricalEstimates(TransferStateChangeEvent transferStateChangeEvent) {
        log.info("[EstimatorService] Fetching historical estimates for transfer: #{}", transferStateChangeEvent.getTransferId());
        try {
            return deliveryEstimatorClient.getHistoricalEstimations(transferStateChangeEvent.getTransferId());
        } catch (WebClientResponseException.GatewayTimeout ex) {
            log.warn(String.format("Unable to fetch historical estimates for transfer: #%d", transferStateChangeEvent.getTransferId()), ex);
            throw new EstimatorClientException("Unable to fetch historical estimates for transfer: #" + transferStateChangeEvent.getTransferId());
        }

    }

    public Map<String, EstimateWithDelay> calculateEstimatesWithDelay(long transferId,
                                                                      Set<CalculationRequest> calculationRequest) {
        log.info("[calculateEstimatesWithDelay] Fetching estimates for transfer with ID: #{} and no of calculation requests #{}", transferId,
            calculationRequest.size());
        try {
            return deliveryEstimatorClient.calculateEstimatesWithDelay(calculationRequest);
        } catch (WebClientResponseException.GatewayTimeout ex) {
            log.warn(String.format("Unable to calculate estimates for transfer: #%d", transferId), ex);
            throw new EstimatorClientException("Unable to calulate estimates for transfer: #" + transferId);
        }
    }

    public static HistoricalEstimationDto getHistoricalEstimationForReceivedState(List<HistoricalEstimationDto> historicalEstimationsForTransfer) {
        return historicalEstimationsForTransfer.stream()
            .filter(historicalEstimationDto -> STATE_CHANGE_RECEIVED.name()
                .equals(historicalEstimationDto.getTrigger()))
            .findFirst()
            .orElseThrow(() -> new TransferEstimatesProcessingException("Can't find historical estimation for received state."));
    }

    public static String getPayinMethod(HistoricalEstimationDto historicalEstimationDto) {
        if ("REGULAR".equalsIgnoreCase(historicalEstimationDto.getPayinChannel())) {
            return "BANK_TRANSFER";
        }
        return historicalEstimationDto.getPayinChannel();
    }

    public static String getPayinMethod(String payinMethod) {
        if ("REGULAR".equalsIgnoreCase(payinMethod)) {
            return "BANK_TRANSFER";
        }
        return payinMethod;
    }

    public static String getPayoutChannel(HistoricalEstimationDto historicalEstimationDto) {
        if ("BALANCE".equalsIgnoreCase(historicalEstimationDto.getPayoutChannel())) {
            return "BALANCE";
        }
        return "BANK_TRANSFER";
    }

    public static String getPayoutChannel(Set<String> payoutChannels) {
        if (payoutChannels.contains("BANK_TRANSFER")) {
            return "BANK_TRANSFER";
        } else if (payoutChannels.contains("BALANCE")) {
            return "BALANCE";
        }
        return "BANK_TRANSFER";
    }

    public String getQuoteIdForCalculatingEstimates(TransferDto transferDto) {
        if(systemOptionService.getBooleanValue("JPN_USE_QUOTE_ID_FOR_DUMMY_ESTIMATES", false) && transferDto.getQuoteUuid() != null) {
            return transferDto.getQuoteUuid();
        }
        return "type1-quote-" + transferDto.getId();
    }
}


