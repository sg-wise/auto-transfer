package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.TaskType;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;

import java.time.Duration;

@Getter
@Builder
@Data
public class TaskParams {
    private TaskType taskType;
    private Duration delayInMillis;
}
