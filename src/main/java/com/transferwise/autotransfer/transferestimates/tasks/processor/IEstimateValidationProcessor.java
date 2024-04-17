package com.transferwise.autotransfer.transferestimates.tasks.processor;

import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.entity.TransferDto;

public interface IEstimateValidationProcessor {
    EstimateValidationTaskSubType handlesValidationTaskSubtype();

    ISyncTaskProcessor.ProcessResult processEstimateValidation(EstimateValidationDto payload,
                                                               TransferDto transferDto,
                                                               long processingTriesCount);
}
