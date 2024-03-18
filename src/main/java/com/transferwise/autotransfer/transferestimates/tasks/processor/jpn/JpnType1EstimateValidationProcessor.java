package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn;

import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.autotransfer.transferestimates.tasks.processor.IEstimateValidationProcessor;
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

        RequestStateName currentTransferState = RequestStateName.valueOf(transferDto.getState());
        if (TRANSFER_STATES_FOR_INITIATING_AUTO_REFUND.contains(currentTransferState)) {
            log.info("[JpnType1EstimateValidationProcessor] Initiating auto-refund since transfer #{} is still in {} state.", transferDto.getId(),
                transferDto.getState());
            TransferServiceClientResponse<TransferStateChangeEvent> cancellationResponse = transferServiceClient.states()
                .markTransferCanceled(transferDto.getId(), "auto-transfer")
                .block();
            if (cancellationResponse != null && cancellationResponse.isSuccess()) {
                TransferStateChangeEvent cancelTransferResponse = cancellationResponse.getBody();
                log.info("[JpnType1EstimateValidationProcessor] Successfully cancelled the transfer #{} and new state is: {}", transferDto.getId(),
                    cancelTransferResponse.getNewState());
                //update details in JVS -  as cancelled
            }
        } else {
            log.info(
                "[JpnType1EstimateValidationProcessor] Transfer already processed, and not eligible for auto-refund. Transfer ID: #{} and state: {}",
                transferDto.getId(), transferDto.getState());
            //no refund
            //update details in JVS.
        }
        return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
    }
}
