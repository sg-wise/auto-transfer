package com.transferwise.autotransfer.transferestimates.tasks.handler;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.tasks.processor.ScheduleEstimateValidationTaskProcessor;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@RequiredArgsConstructor
public class ScheduleEstimateValidationTaskConfig {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final ScheduleEstimateValidationTaskProcessor scheduleEstimateValidationTaskProcessor;

    @Bean
    public ITaskHandler scheduleEstimateValidationTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(TaskType.SCHEDULE_ESTIMATE_VALIDATION.name(), scheduleEstimateValidationTaskProcessor,
            new ExponentialTaskRetryPolicy().setDelay(Duration.ofMinutes(1))
                .setMaxCount(6)
                .setMaxDelay(Duration.ofMinutes(30)));
    }
}
