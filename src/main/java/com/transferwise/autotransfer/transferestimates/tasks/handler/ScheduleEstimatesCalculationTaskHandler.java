package com.transferwise.autotransfer.transferestimates.tasks.handler;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.transferestimates.tasks.processor.ScheduleEstimatesCalculationTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ScheduleEstimatesCalculationTaskHandler {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final ScheduleEstimatesCalculationTaskProcessor transferStateChangeEventTaskProcessor;

    @Bean
    public ITaskHandler transferStateChangeEventProcessor() {
        return taskConfigurationHelper.buildTaskHandler(TaskType.SCHEDULE_ESTIMATES_CALCULATION.name(),
            transferStateChangeEventTaskProcessor);
    }
}
