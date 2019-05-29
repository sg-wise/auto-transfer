package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.tasks.DepositEventPrecondition;
import com.transferwise.autotransfer.tasks.handler.DepositIssueTaskHandler;
import com.transferwise.autotransfer.tasks.handler.DepositTaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TaskConfig {

	@Bean
	ITaskHandler deposiTaskHander() {
		return new DepositTaskHandler();
	}
	@Bean
	ITaskHandler depositIssueTaskHandler(){
		return new DepositIssueTaskHandler();
	}
}
