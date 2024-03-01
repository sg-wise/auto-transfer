package com.transferwise.autotransfer.transferestimates.dto;

import com.transferwise.autotransfer.transferestimates.enums.ValidateEstimatesTaskSubType;
import lombok.Builder;
import lombok.Data;

import java.time.ZonedDateTime;

@Data
@Builder
public class ScheduleEstimationValidationDto {
    private ZonedDateTime estimatedTime;
    private ValidateEstimatesTaskSubType taskSubType;
}
