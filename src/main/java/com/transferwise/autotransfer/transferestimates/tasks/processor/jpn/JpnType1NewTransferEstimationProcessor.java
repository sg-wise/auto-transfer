package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn;

import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.transferestimates.service.QuoteService;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1ShadowService;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.deliveryestimator.api.TransferState;
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient;
import com.transferwise.deliveryestimator.api.request.CalculationRequest;
import com.transferwise.deliveryestimator.api.response.EstimateWithDelay;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1NewTransferEstimationProcessor implements ISyncTaskProcessor {
    private final JsonConverter jsonConverter;
    private final DeliveryEstimatorClient deliveryEstimatorClient;
    private final QuoteService quoteService;
    private final JpnType1ShadowService jpnType1ShadowService;

    @Override
    public ProcessResult process(ITask task) {
        TransferStateChangeEvent event = jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
        log.info("Consumed TSCE for type 1 transfer in new state with id: {} and taskID: {}", event.getTransferId(), task.getId()
            .toString());

        if (event.getTransferSnapshot() == null) {
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }

        TransferDto transferDto = event.getTransferSnapshot();
        BigDecimal transferAmountForType1Transfer =
            jpnType1ShadowService.getSourceAmountForType1TransferInCurrency(SiteCurrency.valueOf(transferDto.getSourceCurrency()));

        QuoteClient.QuoteResponse quoteResponse = quoteService.newQuoteFromTransferDtoAndSourceAmount(transferDto, transferAmountForType1Transfer);
        log.info("[JpnType1NewTransferEstimationProcessor] Received quote response for transfer #{}: QuoteID: #{}, paymentOptions: {} options",
            transferDto.getId(), quoteResponse.getId(), quoteResponse.getPaymentOptions()
                .size());

        Set<CalculationRequest> estimationCalculationRequests = quoteResponse.getPaymentOptions()
            .stream()
            .map(paymentOption -> prepareCalculationRequestForType1Transfer(transferDto, event, transferAmountForType1Transfer, quoteResponse,
                paymentOption))
            .collect(Collectors.toSet());
        log.info("[JpnType1NewTransferEstimationProcessor] Prepared {} estimation requests for transfer #{}. ", estimationCalculationRequests.size(),
            transferDto.getId());

        Map<String, EstimateWithDelay> estimatorResponse = deliveryEstimatorClient.calculateEstimatesWithDelay(estimationCalculationRequests);
        log.info("[JpnType1NewTransferEstimationProcessor] Estimator response {} for transfer #{}. ", estimatorResponse, transferDto.getId());

        populateDetailsInJvs(event, estimationCalculationRequests, estimatorResponse);

        return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
    }

    private void populateDetailsInJvs(TransferStateChangeEvent event,
                                      Set<CalculationRequest> calculationRequests,
                                      Map<String, EstimateWithDelay> estimatesMap) {
        //TODO: Implement this once ASIA-10147 is complete.
    }

    private CalculationRequest prepareCalculationRequestForType1Transfer(TransferDto transferDto,
                                                                         TransferStateChangeEvent event,
                                                                         BigDecimal transferAmountForType1Transfer,
                                                                         QuoteClient.QuoteResponse quoteResponse,
                                                                         QuoteClient.PaymentOptionResponse paymentOption) {
        Instant currentTime = Instant.now(ClockHolder.getClock());
        return CalculationRequest.builder()
            .quoteId(quoteResponse.getId())
            .calculationRequestId(paymentOption.getPayIn())
            .sourceAmount(transferAmountForType1Transfer.doubleValue())
            .sourceCurrency(SiteCurrency.valueOf(transferDto.getSourceCurrency()))
            .targetCurrency(SiteCurrency.valueOf(transferDto.getTargetCurrency()))
            .userId(transferDto.getUserId())
            .profileId(transferDto.getProfileId())
            .transferState(TransferState.valueOf(event.getNewState()))
            .currentStateTime(Date.from(currentTime))
            .build();
    }
}
