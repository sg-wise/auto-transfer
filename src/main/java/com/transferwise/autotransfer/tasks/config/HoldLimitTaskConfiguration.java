package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.processor.HoldLimitAutoConversionTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.HoldLimitRefundTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.HoldLimitTransferFromBalanceReservationTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class HoldLimitTaskConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;

    @Bean
    public ITaskHandler holdLimitTransferFromBalanceReservationTaskHandler(HoldLimitTransferFromBalanceReservationTaskProcessor processor) {
        return taskConfigurationHelper.buildTaskHandler(TaskType.HOLD_LIMIT_TRANSFER_FROM_BALANCE_RESERVATION.name(), processor);
    }

    @Bean
    public ITaskHandler holdLimitAutoConversionTaskHandler(HoldLimitAutoConversionTaskProcessor processor) {
        return taskConfigurationHelper.buildTaskHandler(TaskType.HOLD_LIMIT_AUTO_CONVERSION.name(), processor);
    }

    @Bean
    public ITaskHandler holdLimitRefundTaskHandler(HoldLimitRefundTaskProcessor processor) {
        return taskConfigurationHelper.buildTaskHandler(TaskType.HOLD_LIMIT_REFUND.name(), processor);
    }
}
