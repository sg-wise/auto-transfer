package com.transferwise.autotransfer.transferestimates.tasks.processor;

import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.autotransfer.transferestimates.tasks.TransferEstimationTasksProcessorFactory;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.client.v3.TransferServiceClientV3;
import com.transferwise.transfer.client.v3.dto.TransferServiceClientResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EstimateValidationTaskProcessor implements ISyncTaskProcessor {
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final TransferServiceClientV3 transferServiceClientV3;
    private final TransferEstimationTasksProcessorFactory transferEstimationTasksProcessorFactory;

    @Override
    public ProcessResult process(ITask task) {
        EstimateValidationDto event = jsonConverter.toObject(task.getData(), EstimateValidationDto.class);
        log.info("[EstimateValidationTaskProcessor] Received event for validating estimates for transferId: #{}", event.getTransferId());

        TransferServiceClientResponse<TransferDto> getTransferResponse = transferServiceClientV3.transfers()
            .getById(event.getTransferId())
            .block();

        if (getTransferResponse == null || !getTransferResponse.isSuccess()) {
            log.warn(
                "[EstimateValidationTaskProcessor] Cannot get transfer from transfer-service, retrying the task. Transfer ID: #{}, error message: {}",
                event.getTransferId(), getTransferResponse != null ? getTransferResponse.getErrorMessage() : "N/A");
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }

        TransferDto transferDto = getTransferResponse.getBody();

        IEstimateValidationProcessor estimateValidationProcessor =
            transferEstimationTasksProcessorFactory.getHandlerForEstimateValidation(EstimateValidationTaskSubType.valueOf(task.getSubType()));

        if (estimateValidationProcessor == null) {
            log.warn("[EstimateValidationTaskProcessor] No processor found for task subtype: {}, transfer #{}, profile: {}", task.getSubType(),
                event.getTransferId(), event.getProfileId());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }

        log.info("[EstimateValidationTaskProcessor] Processing with transferId: #{}", event.getTransferId());
        return estimateValidationProcessor.processEstimateValidation(event, transferDto, task.getProcessingTriesCount());
    }

}
