package com.transferwise.autotransfer.transferestimates.tasks.handler;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.tasks.processor.ValidatingTransferEstimatesTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class ValidatingTransferEstimatesTaskConfig {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final ValidatingTransferEstimatesTaskProcessor validatingTransferEstimatesTaskProcessor;

    @Bean
    public ITaskHandler validatingTransferEstimatesTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(TaskType.VALIDATING_TRANSFER_ESTIMATES.name(),
            validatingTransferEstimatesTaskProcessor);
    }
}
