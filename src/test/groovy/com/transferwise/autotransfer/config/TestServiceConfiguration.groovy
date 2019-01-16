package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.balance.FakeBalanceClient
import com.transferwise.autotransfer.client.ninjas.FakeNinjasClient
import com.transferwise.autotransfer.client.ninjas.NinjasClient
import com.transferwise.autotransfer.client.payin.FakePayinClient
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.transfer.FakeTransferClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.DepositAutoTransferPipeline
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.MockClock
import io.micrometer.core.instrument.simple.SimpleConfig
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary

@TestConfiguration
class TestServiceConfiguration {
	@Bean
	@Primary
	@Qualifier("cached")
	BalanceClient cachedBalanceClient() {
		return new FakeBalanceClient()
	}

	@Bean
	@Primary
	@Qualifier("non-cached")
	BalanceClient restbalanceClient() {
		return new FakeBalanceClient()
	}

	@Bean
	@Primary
	@Qualifier("cached")
	ProfileClient cachedProfileClient() {
		return new FakeProfileClient()
	}


	@Bean
	@Primary
	@Qualifier("non-cached")
	public ProfileClient restProfileClient() {
		return new FakeProfileClient()
	}

	@Bean
	@Primary
	PayinServiceClient payinServiceClient() {
		return new FakePayinClient()
	}

	@Bean
	@Primary
	NinjasClient ninjasClient() {
		return new FakeNinjasClient()
	}

	@Bean
	@Primary
	TransferClient transferClient() {
		return new FakeTransferClient()
	}

	@Bean
	@Primary
	@Qualifier("balance_deposit_pipeline")
	AutoTransferPipeline depositAutoTransferPipeline() {
		return new DepositAutoTransferPipeline()
	}

	@Bean
	@Primary
	MeterRegistry meterRegistry() {
		return new SimpleMeterRegistry(SimpleConfig.DEFAULT, new MockClock())
	}
}
