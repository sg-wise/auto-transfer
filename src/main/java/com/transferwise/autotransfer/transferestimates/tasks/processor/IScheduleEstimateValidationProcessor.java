package com.transferwise.autotransfer.transferestimates.tasks.processor;

import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import com.transferwise.transfer.api.TransferStateChangeEvent;

public interface IScheduleEstimateValidationProcessor {
    boolean schedulesEstimateValidation(TransferStateChangeEvent event);

    ScheduleEstimateValidationDto getTimeToRunEstimateValidation(TransferStateChangeEvent transferStateChangeEvent, long processingTriesCount);

    EstimateValidationTaskSubType getValidationTaskSubtype();
}
