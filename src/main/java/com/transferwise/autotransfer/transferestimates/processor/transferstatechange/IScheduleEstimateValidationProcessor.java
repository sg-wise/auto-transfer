package com.transferwise.autotransfer.transferestimates.processor.transferstatechange;

import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto;
import com.transferwise.transfer.api.TransferStateChangeEvent;

public interface IScheduleEstimateValidationProcessor {
    boolean schedulesEstimateValidation(TransferStateChangeEvent event);

    ScheduleEstimateValidationDto getTimeToRunEstimateValidation(TransferStateChangeEvent transferStateChangeEvent);

}
