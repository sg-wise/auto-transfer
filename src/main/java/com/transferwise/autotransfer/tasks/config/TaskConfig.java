package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.handler.BalanceLimitActivationTaskHandler;
import com.transferwise.autotransfer.tasks.handler.BankDetailsPaymentRejectedTaskHandler;
import com.transferwise.autotransfer.tasks.handler.CloseLaunchpadTaskTaskHandler;
import com.transferwise.autotransfer.tasks.handler.DepositIssueTaskHandler;
import com.transferwise.autotransfer.tasks.handler.ExcessMoneyCheckTaskHandler;
import com.transferwise.autotransfer.tasks.handler.ExcessMoneyTransferCheckTaskHandler;
import com.transferwise.autotransfer.tasks.handler.ExcessMoneyTransferFailedTaskHandler;
import com.transferwise.autotransfer.tasks.handler.ExcessMoneyTransferTaskHandler;
import com.transferwise.autotransfer.tasks.handler.MissingExcessMoneyRecipientNotificationTaskHandler;
import com.transferwise.autotransfer.tasks.handler.OpenLaunchpadTaskTaskHandler;
import com.transferwise.autotransfer.tasks.handler.RecurringExcessMoneyCheckTaskHandler;
import com.transferwise.autotransfer.tasks.handler.StartHoldLimitRemediationTaskHandler;
import com.transferwise.autotransfer.tasks.handler.TransferFromBalanceReservationTaskHandler;
import com.transferwise.autotransfer.tasks.processor.BalanceLimitActivationTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.BankDetailsPaymentRejectedTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.CloseLaunchpadTaskTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.DepositIssueTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.ExcessMoneyCheckTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.ExcessMoneyTransferCheckTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.ExcessMoneyTransferFailedTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.ExcessMoneyTransferTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.MissingExcessMoneyRecipientNotificationTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.OpenLaunchpadTaskTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.RecurringExcessMoneyCheckTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.StartHoldLimitRemediationTaskProcessor;
import com.transferwise.autotransfer.tasks.processor.TransferFromBalanceReservationTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TaskConfig {

    @Bean
    ITaskHandler startHoldLimitRemediationTaskHandler(StartHoldLimitRemediationTaskProcessor processor) {
        return new StartHoldLimitRemediationTaskHandler(processor);
    }

    @Bean
    ITaskHandler transferFromBalanceReservationTaskHandler(TransferFromBalanceReservationTaskProcessor processor) {
        return new TransferFromBalanceReservationTaskHandler(processor);
    }

    @Bean
    ITaskHandler closeLaunchpadTaskTaskHandler(CloseLaunchpadTaskTaskProcessor processor) {
        return new CloseLaunchpadTaskTaskHandler(processor);
    }

    @Bean
    ITaskHandler openLaunchpadTaskTaskHandler(OpenLaunchpadTaskTaskProcessor processor) {
        return new OpenLaunchpadTaskTaskHandler(processor);
    }

    @Bean
    ITaskHandler excessMoneyTransferTaskHandler(ExcessMoneyTransferTaskProcessor processor) {
        return new ExcessMoneyTransferTaskHandler(processor);
    }

    @Bean
    ITaskHandler excessMoneyTransferCheckTaskHandler(ExcessMoneyTransferCheckTaskProcessor processor) {
        return new ExcessMoneyTransferCheckTaskHandler(processor);
    }

    @Bean
    ITaskHandler excessMoneyTransferFailedTaskHandler(ExcessMoneyTransferFailedTaskProcessor processor) {
        return new ExcessMoneyTransferFailedTaskHandler(processor);
    }

    @Bean
    ITaskHandler excessMoneyCheckTaskHandler(ExcessMoneyCheckTaskProcessor processor) {
        return new ExcessMoneyCheckTaskHandler(processor);
    }

    @Bean
    ITaskHandler depositIssueTaskHandler(DepositIssueTaskProcessor processor) {
        return new DepositIssueTaskHandler(processor);
    }

    @Bean
    ITaskHandler missingExcessMoneyRecipientNotificationTaskHandler(MissingExcessMoneyRecipientNotificationTaskProcessor processor) {
        return new MissingExcessMoneyRecipientNotificationTaskHandler(processor);
    }

    @Bean
    ITaskHandler recurringExcessMoneyCheckTaskHandler(RecurringExcessMoneyCheckTaskProcessor processor) {
        return new RecurringExcessMoneyCheckTaskHandler(processor);
    }

    @Bean
    ITaskHandler mcaActivationTaskHandler(BalanceLimitActivationTaskProcessor processor) {
        return new BalanceLimitActivationTaskHandler(processor);
    }

    @Bean
    ITaskHandler bankDetailsPaymentRejectedTaskHandler(BankDetailsPaymentRejectedTaskProcessor processor) {
        return new BankDetailsPaymentRejectedTaskHandler(processor);
    }
}
