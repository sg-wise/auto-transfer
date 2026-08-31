package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.handler.*;
import com.transferwise.autotransfer.tasks.processor.*;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TaskConfig {

    @Bean
    ITaskHandler indiaInPersonKycDeferredTopupSetupTaskHandler(IndiaInPersonKycDeferredTopupSetupTaskProcessor processor) {
        return new IndiaInPersonKycDeferredTopupSetupTaskHandler(processor);
    }

    @Bean
    ITaskHandler startHoldLimitRemediationTaskHandler(StartHoldLimitRemediationTaskProcessor processor) {
        return new StartHoldLimitRemediationTaskHandler(processor);
    }

    @Bean
    ITaskHandler startHoldLimitRemediationDelayedTaskHandler(StartHoldLimitRemediationDelayedTaskProcessor processor) {
        return new StartHoldLimitRemediationDelayedTaskHandler(processor);
    }

    @Bean
    ITaskHandler processInvestmentStateChangeForHoldLimitRemediationTaskHandler(ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor processor) {
        return new ProcessInvestmentStateChangeForHoldLimitRemediationTaskHandler(processor);
    }

    @Bean
    ITaskHandler transferFromBalanceReservationTaskHandler(TransferFromBalanceReservationTaskProcessor processor) {
        return new TransferFromBalanceReservationTaskHandler(processor);
    }

    @Bean
    ITaskHandler closeHoldLimitBreachTaskHandler(CloseHoldLimitBreachTaskTaskProcessor processor) {
        return new CloseHoldLimitBreachTaskTaskHandler(processor);
    }

    @Bean
    ITaskHandler openHoldLimitBreachTaskTaskHandler(OpenHoldLimitBreachTaskTaskProcessor processor) {
        return new OpenLaunchpadTaskTaskHandler(processor);
    }

    @Bean
    ITaskHandler holdLimitReservationReleaseTaskHandler(HoldLimitReservationReleaseTaskProcessor processor) {
        return new HoldLimitReservationReleaseTaskHandler(processor);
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

    @Bean
    ITaskHandler ineligibleReceiveAutoRefundTaskHandler(IneligibleDepositRefundTaskProcessor processor) {
        return new IneligibleDepositAutoRefundTaskHandler(processor);
    }

    @Bean
    ITaskHandler moveGroupExcessFundsTaskHandler(MoveGroupExcessFundTaskProcessor processor) {
        return new MoveGroupExcessFundTaskHandler(processor);
    }

    @Bean
    ITaskHandler profileGroupExcessFundTaskHandler(ProfileGroupExcessFundTaskProcessor processor) {
        return new ProfileGroupExcessFundTaskHandler(processor);
    }
}
