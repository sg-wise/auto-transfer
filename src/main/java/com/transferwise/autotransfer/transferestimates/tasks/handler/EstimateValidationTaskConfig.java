package com.transferwise.autotransfer.transferestimates.tasks.handler;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.tasks.processor.EstimateValidationTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class EstimateValidationTaskConfig {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final EstimateValidationTaskProcessor estimateValidationTaskProcessor;

    @Bean
    public ITaskHandler estimateValidationTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(TaskType.ESTIMATE_VALIDATION.name(),
            estimateValidationTaskProcessor);
    }
}
