package com.transferwise.autotransfer.transferestimates.dto;

import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType;
import lombok.Builder;
import lombok.Data;

import java.time.ZonedDateTime;

@Data
@Builder
public class ScheduleEstimateValidationDto {
    private ZonedDateTime estimatedTime;
    private EstimateValidationTaskSubType taskSubType;
}
