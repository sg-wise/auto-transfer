package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.client.accountDetails.AccountDetailsClient
import com.transferwise.autotransfer.client.accountDetails.FakeAccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.FakeAsiaGatewayClient
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.balance.FakeBalanceClient
import com.transferwise.autotransfer.client.bss.BssClient
import com.transferwise.autotransfer.client.bss.FakeBssClient
import com.transferwise.autotransfer.client.depositAccount.DepositAccountClient
import com.transferwise.autotransfer.client.depositAccount.FakeDepositAccountClient
import com.transferwise.autotransfer.client.identity.FakeIdentityClient
import com.transferwise.autotransfer.client.identity.IdentityClient
import com.transferwise.autotransfer.client.ninjas.FakeNinjasClient
import com.transferwise.autotransfer.client.ninjas.NinjasClient
import com.transferwise.autotransfer.client.notification.FakeNotificationClient
import com.transferwise.autotransfer.client.notification.NotificationClient
import com.transferwise.autotransfer.client.payin.FakePayinClient
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.FakeQuoteClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.rate.FakeSimpleRateClient
import com.transferwise.autotransfer.client.transfer.FakeTransferClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.DepositAutoTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import com.transferwise.autotransfer.infrastructure.service.AuthenticationService
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules
import com.transferwise.autotransfer.infrastructure.service.UserTagsService
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient
import com.transferwise.autotransfer.service.messaging.notification.LogNotificationService
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.tasks.impl.tokafka.IToKafkaSenderService
import ee.tw.rate.api.SimpleRateClient
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.MockClock
import io.micrometer.core.instrument.simple.SimpleConfig
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.mockito.Mockito
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.testcontainers.shaded.com.google.common.collect.ImmutableSet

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
	AccountDetailsClient accountDetailsClient() {
		return new FakeAccountDetailsClient()
	}

	@Bean
	@Primary
	QuoteClient quoteClient() {
		return new FakeQuoteClient()
	}

	@Bean
	@Primary
	NotificationService notificationService() {
		return new LogNotificationService()
	}

	@Bean
	@Primary
	NotificationClient notificationClient() {
		return new FakeNotificationClient();
	}

	@Bean
	@Primary
	IdentityClient identityClient() {
		return new FakeIdentityClient();
	}

	@Bean
	@Primary
	AsyncTransferClient asyncTransferClient(IToKafkaSenderService kafkaSenderService) {
		return new AsyncTransferClient(kafkaSenderService)
	}

	@Bean
	@Primary
	AsyncLinkingClient asyncLinkingClient(IToKafkaSenderService kafkaSenderService) {
		return new AsyncLinkingClient(kafkaSenderService)
	}

	@Bean
	@Primary
	SimpleRateClient simpleRateClient() {
		return new FakeSimpleRateClient()
	}

	@Bean
	@Primary
	AsiaGatewayClient asiaGatewayClient() {
		return new FakeAsiaGatewayClient()
	}

	@Bean
	@Primary
	ExcessMoneyConditionService excessMoneyConditionService() {
		return new ExcessMoneyConditionService(
				cachedProfileClient(),
				cachedBalanceClient(),
				simpleRateClient(),
				Mockito.mock(FeatureServiceClient),
				ImmutableSet.of(
					ExcessMoneyMockRules.defaultTestRuleForMalaysia,
					ExcessMoneyMockRules.defaultTestRuleForSingapore
				)
		)
	}

	@Bean
	@Primary
	AuthenticationService authenticationService() {
		return new AuthenticationService(identityClient());
	}

	@Bean
	@Primary
	IToKafkaSenderService iToKafkaSenderService() {
		return new IToKafkaSenderService() {
			void sendMessage(IToKafkaSenderService.SendMessageRequest request) {}
			void sendMessages(IToKafkaSenderService.SendMessagesRequest request) {}
		}
	}

	@Bean
	@Primary
	UserTagsService userTagsService() {
		return new UserTagsService(ninjasClient());
	}

	@Bean
	@Primary
	@Qualifier("balance_deposit_pipeline")
	AutoTransferPipeline depositAutoTransferPipeline() {
		return new DepositAutoTransferPipeline()
	}

	@Bean
	@Primary
	@Qualifier("deposit_issue_pipeline")
	AutoTransferPipeline depositIssueTransferPipeline() {
		return new DepositIssueTransferPipeline()
	}

	@Bean
	@Primary
	MeterRegistry meterRegistry() {
		return new SimpleMeterRegistry(SimpleConfig.DEFAULT, new MockClock())
	}

	@Bean
	@Primary
	DepositAccountClient depositAccountClient() {
		return new FakeDepositAccountClient()
	}

	@Bean
	@Primary
	BssClient bssClient() {
		return new FakeBssClient()
	}
}
