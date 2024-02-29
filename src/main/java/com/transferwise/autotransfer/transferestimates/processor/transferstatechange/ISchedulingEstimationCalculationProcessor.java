package com.transferwise.autotransfer.transferestimates.processor.transferstatechange;

import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimationValidationDto;
import com.transferwise.transfer.api.TransferStateChangeEvent;

public interface ISchedulingEstimationCalculationProcessor {
    boolean handlesEstimationCalculation(TransferStateChangeEvent event);

    ScheduleEstimationValidationDto getExpectedTimeToRunEstimationValidation(TransferStateChangeEvent transferStateChangeEvent);

}
