package com.transferwise.autotransfer.transferestimates.dto;

import lombok.Builder;
import lombok.Data;

import java.time.ZonedDateTime;

@Data
@Builder
public class ScheduleEstimationValidationDto {
    private ZonedDateTime estimatedTime;
    private String taskSubType;
}
