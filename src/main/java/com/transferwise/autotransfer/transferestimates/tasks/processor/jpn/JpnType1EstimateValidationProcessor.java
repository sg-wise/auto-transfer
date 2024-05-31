package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.autotransfer.transferestimates.exception.TransferEstimatesProcessingException;
import com.transferwise.autotransfer.transferestimates.exception.jpn.JpnType1ProcessingException;
import com.transferwise.autotransfer.transferestimates.service.EstimatorClientException;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1ShadowService;
import com.transferwise.autotransfer.transferestimates.tasks.handler.EstimateValidationTaskConfig;
import com.transferwise.autotransfer.transferestimates.tasks.processor.IEstimateValidationProcessor;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.japan.type1.interfaces.JpnType1TransferDto;
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus;
import com.transferwise.japan.type1.interfaces.shadow.SaveOrUpdateType1ShadowTransfersRequestDto;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.TasksService;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.client.v3.TransferServiceClientV3;
import com.transferwise.transfer.client.v3.dto.TransferServiceClientResponse;
import ee.tw.ss.dto.response.TransferCaseDto;
import ee.tw.ss.transfer.TransferSelfServiceClient;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.transferwise.autotransfer.transferestimates.TransferEstimateUtils.JPN_TYPE1_AUTO_REFUNDS_METRIC_NAME_PREFIX;
import static com.transferwise.autotransfer.transferestimates.TransferEstimateUtils.SOURCE_CURRENCY;
import static com.transferwise.autotransfer.transferestimates.TransferEstimateUtils.TARGET_CURRENCY;
import static com.transferwise.autotransfer.transferestimates.TransferEstimateUtils.TRANSFER_STATE;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1EstimateValidationProcessor implements IEstimateValidationProcessor {
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final TransferServiceClientV3 transferServiceClient;
    private final JpnType1Service jpnType1Service;
    private final JpnType1ShadowService jpnType1ShadowService;
    private final TransferSelfServiceClient transferSelfServiceClient;
    private final ISystemOptionService systemOptionService;
    private final MeterRegistry meterRegistry;
    private final TasksService tasksService;

    private static final List<RequestStateName> TRANSFER_STATES_FOR_INITIATING_AUTO_REFUND =
        List.of(RequestStateName.RECEIVED, RequestStateName.READY_FOR_CONVERSION, RequestStateName.RECEIVED_WAITING_RECIPIENT_DETAILS);

    private static final Set<String> DEFAULT_SELF_SERVICE_CASE_TYPES_TO_SKIP_AUTO_REFUND = Set.of("NAME_MISMATCH", "RATE_CONFIRMATION");

    @Override
    public EstimateValidationTaskSubType handlesValidationTaskSubtype() {
        return EstimateValidationTaskSubType.JAPAN_TYPE_1;
    }

    @Override
    public ISyncTaskProcessor.ProcessResult processEstimateValidation(EstimateValidationDto payload,
                                                                      TransferDto transferDto,
                                                                      long processingTriesCount) {
        try {
            log.info("[JpnType1EstimateValidationProcessor] Processing estimate validation for transfer #{} in state {}", transferDto.getId(),
                transferDto.getState());

            JpnType1TransferDto jpnType1TransferDto = null;
            boolean isJpnType1Transfer = jpnType1Service.isJpnType1Transfer(transferDto);
            if (isJpnType1Transfer) {
                jpnType1TransferDto = jpnType1Service.findType1TransferByTransferId(payload.getTransferId());
            }

            RequestStateName currentTransferState = RequestStateName.valueOf(transferDto.getState());
            List<RequestStateName> historicalTransferStates = transferDto.getStates() != null
                    ? transferDto.getStates().stream().map(state -> RequestStateName.valueOf(state.getType())).toList()
                    : List.of();

            if (!TRANSFER_STATES_FOR_INITIATING_AUTO_REFUND.contains(currentTransferState) || historicalTransferStates.contains(RequestStateName.MATCHED)) {
                log.info(
                    "[JpnType1EstimateValidationProcessor] Transfer already processed, and not eligible for auto-refund. Transfer ID: #{}, state: {} and states: {}",
                    transferDto.getId(), transferDto.getState(), transferDto.getStates());

                if (isJpnType1Transfer) {
                    jpnType1Service.updateType1TransferState(jpnType1TransferDto.getId(), JpnType1TransferStatus.PROCESSED);
                }

                if (jpnType1Service.isJpnType1EstimateRunningInShadowOrLiveMode()) {
                    jpnType1ShadowService.updateJpnType1ShadowTransfer(transferDto.getProfileId(), transferDto.getId(),
                        SaveOrUpdateType1ShadowTransfersRequestDto.builder()
                            .transferStateAtPromisedDeliveryTime(transferDto.getState())
                            .type1ShadowTransferState(JpnType1TransferStatus.PROCESSED)
                            .build());
                }

                return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
            }

            if (jpnType1Service.isJpnType1EstimateRunningInShadowOrLiveMode()) {
                jpnType1ShadowService.updateJpnType1ShadowTransfer(transferDto.getProfileId(), transferDto.getId(),
                    SaveOrUpdateType1ShadowTransfersRequestDto.builder()
                        .transferStateAtPromisedDeliveryTime(transferDto.getState())
                        .type1ShadowTransferState(JpnType1TransferStatus.AUTO_REFUNDED)
                        .build());
            }

            if (!jpnType1Service.isJpnType1EstimateValidationLive()) {
                log.info("[JpnType1EstimateValidationProcessor] Estimate validation not live, skipping cancellation {}", transferDto.getId());
                return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
            }

            if (!isJpnType1Transfer) {
                log.info("[JpnType1EstimateValidationProcessor] Skipping cancellation for Type 2 transfer {}", transferDto.getId());
                return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
            }

            if (!JpnType1TransferStatus.WAITING_FOR_USER_INPUT.equals(jpnType1TransferDto.getType1TransferState()) &&
                isTransferBlockedDueToSelfServiceActionFromUser(transferDto)) {

                deferAutoRefundForTransfers(transferDto, jpnType1TransferDto, payload);
                return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
            }

            publishMetricsForAutoRefundedCases(transferDto, currentTransferState);
            log.info("[JpnType1EstimateValidationProcessor] Initiating auto-refund since transfer #{} is still in {} state.", transferDto.getId(),
                transferDto.getState());

            TransferServiceClientResponse<TransferStateChangeEvent> cancellationResponse = transferServiceClient.states()
                .markTransferCanceled(transferDto.getId(), "auto-transfer")
                .block();

            if (cancellationResponse == null || !cancellationResponse.isSuccess()) {
                log.warn("[processEstimateValidation] Cancellation failed for transfer #{}. Error {}", transferDto.getId(),
                    cancellationResponse != null ? cancellationResponse.getErrors() : "NA");

                jpnType1Service.updateType1TransferState(jpnType1TransferDto.getId(), JpnType1TransferStatus.AUTO_REFUND_FAILED);
                meterRegistry.counter(JPN_TYPE1_AUTO_REFUNDS_METRIC_NAME_PREFIX + "failures")
                    .increment();

                return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
            }

            TransferStateChangeEvent cancelTransferResponse = cancellationResponse.getBody();

            log.info("[JpnType1EstimateValidationProcessor] Successfully cancelled the transfer #{} and new state is: {}", transferDto.getId(),
                cancelTransferResponse.getNewState());

            jpnType1Service.updateType1TransferState(jpnType1TransferDto.getId(), JpnType1TransferStatus.AUTO_REFUNDED);

            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);

        } catch (JpnType1ProcessingException | EstimatorClientException | TransferEstimatesProcessingException ex) {

            if (processingTriesCount >= EstimateValidationTaskConfig.MAX_PROCESSING_TRIES) {
                log.error(String.format("[ERROR] Failed to process estimation validation task for transfer %d and try count: %d", transferDto.getId(),
                    processingTriesCount), ex);
            } else {
                log.warn(
                    String.format("[WARNING] Failed to process estimation validation task for transfer %d and try count: %d", transferDto.getId(),
                        processingTriesCount), ex);
            }

            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }

    private void deferAutoRefundForTransfers(TransferDto transferDto,
                                             JpnType1TransferDto jpnType1TransferDto,
                                             EstimateValidationDto payload) {
        log.info("[JpnType1EstimateValidationProcessor] Deferring refund due to open self-service for transfer {}", transferDto.getId());
        jpnType1Service.updateType1TransferState(jpnType1TransferDto.getId(), JpnType1TransferStatus.WAITING_FOR_USER_INPUT);

        ITasksService.AddTaskResponse addTaskResponse = tasksService.addTask(new ITasksService.AddTaskRequest().setTaskId(UUID.randomUUID())
            .setType(TaskType.ESTIMATE_VALIDATION.name())
            .setSubType(EstimateValidationTaskSubType.JAPAN_TYPE_1.name())
            .setUniqueKey("deferred-estimate-validation-" + EstimateValidationTaskSubType.JAPAN_TYPE_1.name() + "-" + payload.getTransferId())
            .setData(jsonConverter.fromObjectToBytes(EstimateValidationDto.builder()
                .transferId(payload.getTransferId())
                .profileId(payload.getProfileId())
                .build()))
            .setRunAfterTime(ZonedDateTime.now(ClockHolder.getClock())
                .plusMinutes(systemOptionService.getIntValue(SystemOptions.JPN_TYPE1_REFUND_DELAYS_FOR_SELF_SERVICE_IN_MINUTES, 25 * 60))));

        log.info(
            "[JpnType1EstimateValidationProcessor] Created task for running estimate validation again for transfer {}, taskID: {}, add-task-status: {}",
            transferDto.getId(), addTaskResponse.getTaskId(), addTaskResponse.getResult());
    }

    private boolean isTransferBlockedDueToSelfServiceActionFromUser(TransferDto transferDto) {
        List<TransferCaseDto> activeCases = transferSelfServiceClient.getActiveCases(List.of(transferDto.getId()))
            .block();

        if (CollectionUtils.isEmpty(activeCases)) {
            return false;
        }

        log.info("Found ({}) open self services for transfer with id: {}", activeCases.size(), transferDto.getId());
        return activeCases.stream()
            .anyMatch(activeCase -> systemOptionService.getOptionAsSet(SystemOptions.JPN_TYPE1_SELF_SERVICE_LIST_FOR_DEFERRING_AUTO_REFUND,
                    DEFAULT_SELF_SERVICE_CASE_TYPES_TO_SKIP_AUTO_REFUND)
                .contains(activeCase.getType()) && !"closed".equalsIgnoreCase(activeCase.getState()));
    }

    private void publishMetricsForAutoRefundedCases(TransferDto transferDto,
                                                    RequestStateName currentTransferState) {
        meterRegistry.counter(JPN_TYPE1_AUTO_REFUNDS_METRIC_NAME_PREFIX + SOURCE_CURRENCY, SOURCE_CURRENCY, transferDto.getSourceCurrency(),
                TRANSFER_STATE, currentTransferState.name())
            .increment();
        meterRegistry.counter(JPN_TYPE1_AUTO_REFUNDS_METRIC_NAME_PREFIX + TARGET_CURRENCY, TARGET_CURRENCY, transferDto.getSourceCurrency(),
                TRANSFER_STATE, currentTransferState.name())
            .increment();
    }
}
