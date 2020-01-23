package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.handler.DepositIssueTaskHandler;
import com.transferwise.autotransfer.tasks.handler.DepositTaskHandler;
import com.transferwise.autotransfer.tasks.handler.ExcessMoneyCheckTaskHandler;
import com.transferwise.autotransfer.tasks.handler.ExcessMoneyTransferTaskHandler;
import com.transferwise.tasks.TwTasksAutoConfiguration;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration
public class TaskConfig {

	@Bean
	public TwTasksAutoConfiguration.TwTasksDataSourceProvider twTasksDataSourceProvider(DataSource dataSource) {
		return new TwTasksAutoConfiguration.TwTasksDataSourceProvider(dataSource);
	}

	@Bean
	ITaskHandler deposiTaskHander() {
		return new DepositTaskHandler();
	}

	@Bean
	ITaskHandler excessMoneyTransferTaskHandler() {
		return new ExcessMoneyTransferTaskHandler();
	}

	@Bean
	ITaskHandler excessMoneyCheckTaskHandler() {
		return new ExcessMoneyCheckTaskHandler();
	}

	@Bean
	ITaskHandler depositIssueTaskHandler(){
		return new DepositIssueTaskHandler();
	}
}
