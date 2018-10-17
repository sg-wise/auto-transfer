package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.ninjas.FakeNinjasClient
import com.transferwise.autotransfer.client.ninjas.NinjasClient
import com.transferwise.autotransfer.client.payin.FakePayinClient
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient
import com.transferwise.autotransfer.client.balance.FakeBalanceClient
import com.transferwise.autotransfer.client.profile.CachedRestProfileClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.transfer.FakeTransferClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.DepositAutoTransferPipeline
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.context.annotation.Profile
import org.springframework.boot.test.context.TestConfiguration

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
}
