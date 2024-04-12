package com.transferwise.autotransfer.transferestimates.service;

import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient;
import com.transferwise.deliveryestimator.api.request.CalculationRequest;
import com.transferwise.deliveryestimator.api.response.EstimateWithDelay;
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.EstimationTrigger.STATE_CHANGE_RECEIVED;

@Service
@RequiredArgsConstructor
@Slf4j
public class EstimatorService {

    private final DeliveryEstimatorClient deliveryEstimatorClient;

    public List<HistoricalEstimationDto> fetchHistoricalEstimates(TransferStateChangeEvent transferStateChangeEvent) {
        log.info("[EstimatorService] Fetching historical estimates for transfer: #{}", transferStateChangeEvent.getTransferId());
        return deliveryEstimatorClient.getHistoricalEstimations(transferStateChangeEvent.getTransferId());
    }

    public Map<String, EstimateWithDelay> calculateEstimatesWithDelay(long transferId,
                                                                      Set<CalculationRequest> calculationRequest) {
        log.info("[calculateEstimatesWithDelay] Fetching estimates for transfer with ID: #{} and no of calculation requests #{}", transferId,
            calculationRequest.size());
        return deliveryEstimatorClient.calculateEstimatesWithDelay(calculationRequest);
    }

    public static HistoricalEstimationDto getHistoricalEstimationForReceivedState(List<HistoricalEstimationDto> historicalEstimationsForTransfer) {
        return historicalEstimationsForTransfer.stream()
            .filter(historicalEstimationDto -> STATE_CHANGE_RECEIVED.name()
                .equals(historicalEstimationDto.getTrigger()))
            .findFirst()
            .orElseThrow(() -> new RuntimeException("Can't find historical estimation for received state."));
    }

    public static String getPayinMethod(HistoricalEstimationDto historicalEstimationDto) {
        if ("REGULAR".equalsIgnoreCase(historicalEstimationDto.getPayinChannel())) {
            return "BANK_TRANSFER";
        }
        return historicalEstimationDto.getPayinChannel();
    }
}


