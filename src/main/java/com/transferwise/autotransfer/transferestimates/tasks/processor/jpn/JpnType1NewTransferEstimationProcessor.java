package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.transferestimates.exception.TransferEstimatesProcessingException;
import com.transferwise.autotransfer.transferestimates.exception.jpn.JpnType1ProcessingException;
import com.transferwise.autotransfer.transferestimates.service.EstimatorClientException;
import com.transferwise.autotransfer.transferestimates.service.EstimatorService;
import com.transferwise.autotransfer.transferestimates.service.QuoteService;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1ShadowService;
import com.transferwise.autotransfer.transferestimates.tasks.handler.jpn.JpnType1NewTransferEstimationTaskConfig;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.deliveryestimator.api.request.CalculationRequest;
import com.transferwise.deliveryestimator.api.response.EstimateWithDelay;
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus;
import com.transferwise.japan.type1.interfaces.shadow.SaveOrUpdateType1ShadowTransfersRequestDto;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.transferwise.autotransfer.transferestimates.service.EstimatorService.getPayinMethod;
import static com.transferwise.autotransfer.transferestimates.service.EstimatorService.getPayoutChannel;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1NewTransferEstimationProcessor implements ISyncTaskProcessor {
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final EstimatorService estimatorService;
    private final QuoteService quoteService;
    private final JpnType1ShadowService jpnType1ShadowService;
    private final TaskConfigurationHelper taskConfigurationHelper;

    @Override
    public ProcessResult process(ITask task) {
        // Temporary logic to migrate to wkp
        if (taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(task)) {
            jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
            log.info("Successfully processed transfer state (new) change event with {}. Skip processing and mark task as done", task.getSubType());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        }
        TransferStateChangeEvent event = jsonConverter.toObject(task.getData(), TransferStateChangeEvent.class);
        log.info("Consumed TSCE for type 1 transfer in new state with id: {} and taskID: {} and event time: {}", event.getTransferId(), task.getId()
            .toString(), event.getEventTime());

        if (event.getTransferSnapshot() == null) {
            log.error("Transfer snapshot is null, should not happen. Transfer ID: #{}", event.getTransferId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
        TransferDto transferDto = event.getTransferSnapshot();

        try {
            BigDecimal transferAmountForType1Transfer =
                jpnType1ShadowService.getSourceAmountForType1TransferInCurrency(transferDto, SiteCurrency.valueOf(transferDto.getSourceCurrency()));

            List<HistoricalEstimationDto> estimationDtos = estimatorService.fetchHistoricalEstimates(event);
            Set<String> payinChannels = estimationDtos.stream()
                .filter(estimationDto -> Objects.equals(estimationDto.getCurrentState(), "NEW"))
                .map(HistoricalEstimationDto::getPayinChannel)
                .collect(Collectors.toSet());
            log.info("[JpnType1NewTransferEstimationProcessor] Received estimator response for transfer #{}, quote #{}, paymentOptions: {} options",
                transferDto.getId(), transferDto.getQuoteUuid(), payinChannels.size());

            if (CollectionUtils.isEmpty(payinChannels)) {
                throw new JpnType1ProcessingException("Unable to find historical estimates in NEW state for transfer: " + transferDto.getId());
            }

            Set<String> payoutChannels = estimationDtos.stream().map(HistoricalEstimationDto::getPayoutChannel).collect(Collectors.toSet());

            Set<CalculationRequest> estimationCalculationRequests = payinChannels
                .stream()
                .map(paymentOption -> jpnType1ShadowService.prepareCalculationRequestForType1Transfer(transferDto, event,
                    transferAmountForType1Transfer,
                    estimatorService.getQuoteIdForCalculatingEstimates(transferDto), getPayinMethod(paymentOption), getPayoutChannel(payoutChannels)))
                .collect(Collectors.toSet());
            log.info("[JpnType1NewTransferEstimationProcessor] Prepared {} estimation requests for transfer #{}. ",
                estimationCalculationRequests.size(),
                transferDto.getId());

            Map<String, EstimateWithDelay> estimatorResponse =
                estimatorService.calculateEstimatesWithDelay(transferDto.getId(), estimationCalculationRequests);
            log.info("[JpnType1NewTransferEstimationProcessor] Estimator response {} for transfer #{}. ", estimatorResponse, transferDto.getId());

            prepareAndPopulateDetailsForType2TransfersInReceivedStateInJvs(event, estimationCalculationRequests, estimatorResponse);

            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);

        } catch (JpnType1ProcessingException | EstimatorClientException | TransferEstimatesProcessingException ex) {

            if (task.getProcessingTriesCount() >= JpnType1NewTransferEstimationTaskConfig.MAX_PROCESSING_TRIES) {
                log.error(
                    String.format("[ERROR] Failed to process new transfer estimation task for transfer %d and try count: %d", event.getTransferId(),
                        task.getProcessingTriesCount()), ex);
                //Marking the task as DONE, since we have a fallback for these cases in RECEIVED event processor.
                return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
            } else {
                log.warn(
                    String.format("[WARNING] Failed to process new transfer estimation task for transfer %d and try count: %d", event.getTransferId(),
                        task.getProcessingTriesCount()), ex);
            }

            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }

    }

    private void prepareAndPopulateDetailsForType2TransfersInReceivedStateInJvs(TransferStateChangeEvent event,
                                                                                Set<CalculationRequest> calculationRequests,
                                                                                Map<String, EstimateWithDelay> estimatesMap) {

        SaveOrUpdateType1ShadowTransfersRequestDto.SaveOrUpdateType1ShadowTransfersRequestDtoBuilder
            saveOrUpdateType1ShadowTransfersRequestDtoBuilder = SaveOrUpdateType1ShadowTransfersRequestDto.builder()
            .type1ShadowTransferState(JpnType1TransferStatus.TRANSFER_CREATED);

        saveOrUpdateType1ShadowTransfersRequestDtoBuilder.estimationComponentAtNewState(
            jpnType1ShadowService.prepareEstimationComponentFromCalculationRequestAndEstimations(calculationRequests, estimatesMap));

        jpnType1ShadowService.updateJpnType1ShadowTransfer(event, saveOrUpdateType1ShadowTransfersRequestDtoBuilder.build());
    }
}
