package com.transferwise.autotransfer.transferestimates.tasks.handler.jpn;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.tasks.processor.jpn.JpnType1NewTransferEstimationProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class JpnType1NewTransferEstimationTaskConfig {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final JpnType1NewTransferEstimationProcessor jpnType1NewTransferEstimationProcessor;

    @Bean
    public ITaskHandler jpnType1NewTransferEstimationTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(TaskType.JPN_TYPE_1_NEW_TRANSFER_ESTIMATION.name(), jpnType1NewTransferEstimationProcessor);
    }
}
