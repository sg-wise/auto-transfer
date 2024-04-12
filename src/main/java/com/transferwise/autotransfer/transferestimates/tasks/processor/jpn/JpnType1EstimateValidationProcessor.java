package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn;

import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service;
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1ShadowService;
import com.transferwise.autotransfer.transferestimates.tasks.processor.IEstimateValidationProcessor;
import com.transferwise.japan.type1.interfaces.JpnType1TransferDto;
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus;
import com.transferwise.japan.type1.interfaces.shadow.SaveOrUpdateType1ShadowTransfersRequestDto;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.client.v3.TransferServiceClientV3;
import com.transferwise.transfer.client.v3.dto.TransferServiceClientResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1EstimateValidationProcessor implements IEstimateValidationProcessor {
    private final TransferServiceClientV3 transferServiceClient;
    private final JpnType1Service jpnType1Service;
    private final JpnType1ShadowService jpnType1ShadowService;

    private static final List<RequestStateName> TRANSFER_STATES_FOR_INITIATING_AUTO_REFUND =
        List.of(RequestStateName.RECEIVED, RequestStateName.READY_FOR_CONVERSION, RequestStateName.RECEIVED_WAITING_RECIPIENT_DETAILS);

    @Override
    public EstimateValidationTaskSubType handlesValidationTaskSubtype() {
        return EstimateValidationTaskSubType.JAPAN_TYPE_1;
    }

    @Override
    public ISyncTaskProcessor.ProcessResult processEstimateValidation(EstimateValidationDto payload,
                                                                      TransferDto transferDto) {
        log.info("[JpnType1EstimateValidationProcessor] Processing estimate validation for transfer #{} in state {}", transferDto.getId(),
            transferDto.getState());

        JpnType1TransferDto jpnType1TransferDto = null;
        boolean isJpnType1Transfer = jpnType1Service.isJpnType1Transfer(transferDto);
        if (isJpnType1Transfer) {
            jpnType1TransferDto = jpnType1Service.findType1TransferByTransferId(payload.getTransferId());
        }

        RequestStateName currentTransferState = RequestStateName.valueOf(transferDto.getState());

        if (jpnType1Service.isJpnType1EstimateRunningInShadowOrLiveMode()) {
            jpnType1ShadowService.updateJpnType1ShadowTransfer(transferDto.getProfileId(), transferDto.getId(),
                SaveOrUpdateType1ShadowTransfersRequestDto.builder()
                    .transferStateAtPromisedDeliveryTime(transferDto.getState())
                    .build());
        }

        if (!TRANSFER_STATES_FOR_INITIATING_AUTO_REFUND.contains(currentTransferState)) {
            log.info(
                "[JpnType1EstimateValidationProcessor] Transfer already processed, and not eligible for auto-refund. Transfer ID: #{} and state: {}",
                transferDto.getId(), transferDto.getState());

            if (isJpnType1Transfer) {
                jpnType1Service.updateType1TransferState(jpnType1TransferDto.getId(), JpnType1TransferStatus.PROCESSED);
            }

            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        }

        if (!jpnType1Service.isJpnType1EstimateValidationLive()) {
            log.info("[JpnType1EstimateValidationProcessor] Estimate validation not live, skipping cancellation {}", transferDto.getId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        }

        if (!isJpnType1Transfer) {
            log.info("[JpnType1EstimateValidationProcessor] Skipping cancellation for Type 2 transfer {}", transferDto.getId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        }

        log.info("[JpnType1EstimateValidationProcessor] Initiating auto-refund since transfer #{} is still in {} state.", transferDto.getId(),
            transferDto.getState());

        TransferServiceClientResponse<TransferStateChangeEvent> cancellationResponse = transferServiceClient.states()
            .markTransferCanceled(transferDto.getId(), "auto-transfer")
            .block();

        if (cancellationResponse == null || !cancellationResponse.isSuccess()) {
            log.warn("[processEstimateValidation] Cancellation failed for transfer #{}. Error {}", transferDto.getId(),
                cancellationResponse != null ? cancellationResponse.getErrors() : "NA");

            jpnType1Service.updateType1TransferState(jpnType1TransferDto.getId(), JpnType1TransferStatus.AUTO_REFUND_FAILED);

            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        }

        TransferStateChangeEvent cancelTransferResponse = cancellationResponse.getBody();

        log.info("[JpnType1EstimateValidationProcessor] Successfully cancelled the transfer #{} and new state is: {}", transferDto.getId(),
            cancelTransferResponse.getNewState());

        jpnType1Service.updateType1TransferState(jpnType1TransferDto.getId(), JpnType1TransferStatus.AUTO_REFUNDED);

        return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
    }
}
