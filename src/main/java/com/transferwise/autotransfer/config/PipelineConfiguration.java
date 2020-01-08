package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.autotransfer.infrastructure.pipeline.DepositAutoTransferPipeline;
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferPipeline;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PipelineConfiguration {
	@Autowired
	ExcessMoneyConditionService excessMoneyConditionService;

	@Bean
	@Qualifier("balance_deposit_pipeline")
	AutoTransferPipeline depositAutoTransferPipeline() {
		return new DepositAutoTransferPipeline();
	}

	@Bean
	@Qualifier("excess_money_transfer_pipeline")
	AutoTransferPipeline excessMoneyTransferPipeline() {
		return new ExcessMoneyTransferPipeline(excessMoneyConditionService);
	}
}
