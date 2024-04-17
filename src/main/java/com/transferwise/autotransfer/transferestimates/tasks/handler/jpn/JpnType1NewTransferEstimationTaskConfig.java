package com.transferwise.autotransfer.transferestimates.tasks.handler.jpn;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.tasks.processor.jpn.JpnType1NewTransferEstimationProcessor;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@RequiredArgsConstructor
public class JpnType1NewTransferEstimationTaskConfig {
    public static final int MAX_PROCESSING_TRIES = 6;

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final JpnType1NewTransferEstimationProcessor jpnType1NewTransferEstimationProcessor;

    @Bean
    public ITaskHandler jpnType1NewTransferEstimationTaskHandler() {
        return taskConfigurationHelper.buildTaskHandler(TaskType.JPN_TYPE_1_NEW_TRANSFER_ESTIMATION.name(), jpnType1NewTransferEstimationProcessor,
            new ExponentialTaskRetryPolicy().setDelay(Duration.ofMinutes(1))
                .setMaxCount(MAX_PROCESSING_TRIES)
                .setMaxDelay(Duration.ofMinutes(30)));
    }
}
