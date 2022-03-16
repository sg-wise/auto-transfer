package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.handler.*;
import com.transferwise.autotransfer.tasks.processor.*;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TaskConfig {

	@Bean
	ITaskHandler deposiTaskHander(DepositTaskProcessor processor) {
		return new DepositTaskHandler(processor);
	}

	@Bean
	ITaskHandler excessMoneyTransferTaskHandler(ExcessMoneyTransferTaskProcessor processor) {
		return new ExcessMoneyTransferTaskHandler(processor);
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
}
