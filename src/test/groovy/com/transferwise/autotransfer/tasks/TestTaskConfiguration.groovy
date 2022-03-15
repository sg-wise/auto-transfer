package com.transferwise.autotransfer.tasks

import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.DepositAutoTransferPipeline
import com.transferwise.autotransfer.tasks.processor.DepositTaskProcessor
import com.transferwise.common.mapper.DefaultJsonConverter
import com.transferwise.common.mapper.JsonConverter
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import spock.lang.Specification

@Configuration
class TestTaskConfiguration extends Specification {
	@Bean
	@Primary
    DepositTaskProcessor taskProcessor() {
		return new DepositTaskProcessor()
	}

	@Bean
	@Primary
	JsonConverter jsonConverter() {
		return new DefaultJsonConverter()
	}

	@Bean
	@Qualifier("balance_deposit_pipeline")
	AutoTransferPipeline pipeline() {
		return Mock(DepositAutoTransferPipeline.class)
	}

}
