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
import com.transferwise.autotransfer.client.systemOption.FakeSystemOptionService
import com.transferwise.autotransfer.client.transfer.FakeTransferClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.DepositAutoTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.RecurringExcessMoneyCheckPipeline
import com.transferwise.autotransfer.infrastructure.service.AuthenticationService
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.infrastructure.service.UserTagsService
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient
import com.transferwise.autotransfer.service.messaging.notification.LogNotificationService
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient
import com.transferwise.autotransfer.tasks.TestTaskConfiguration
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.notifications.apiclient.clients.sqs.NotificationServiceSQSClient
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.impl.tokafka.IToKafkaSenderService
import com.transferwise.tasks.test.TestTasksService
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

@TestConfiguration
class TestServiceConfiguration {
	@Bean
	@Primary
	@Qualifier("cached")
	BalanceClient cachedBalanceClient() {
		return Mockito.spy(new FakeBalanceClient())
	}

	@Bean
	@Primary
	@Qualifier("non-cached")
	BalanceClient restbalanceClient() {
		return Mockito.spy(new FakeBalanceClient())
	}

	@Bean
	@Primary
	@Qualifier("cached")
	ProfileClient cachedProfileClient() {
		return Mockito.spy(new FakeProfileClient())
	}


	@Bean
	@Primary
	@Qualifier("non-cached")
	public ProfileClient restProfileClient() {
		return Mockito.spy(new FakeProfileClient())
	}

	@Bean
	@Primary
	PayinServiceClient payinServiceClient() {
		return Mockito.spy(new FakePayinClient())
	}

	@Bean
	@Primary
	NinjasClient ninjasClient() {
		return new FakeNinjasClient()
	}

	@Bean
	@Primary
	TransferClient transferClient() {
		return Mockito.spy(new FakeTransferClient())
	}

	@Bean
	@Primary
	AccountDetailsClient accountDetailsClient() {
		return Mockito.spy(new FakeAccountDetailsClient())
	}

	@Bean
	@Primary
	QuoteClient quoteClient() {
		return Mockito.spy(new FakeQuoteClient())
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
		return Mockito.spy(new FakeSimpleRateClient())
	}

	@Bean
	@Primary
	AsiaGatewayClient asiaGatewayClient() {
		return Mockito.spy(new FakeAsiaGatewayClient())
	}

	@Bean
	@Primary
	FeatureServiceClient featureServiceClient() {
		return Mockito.mock(FeatureServiceClient)
	}

	@Bean
	@Primary
	ISystemOptionService systemOptionService() {
		return new FakeSystemOptionService()
	}

	@Bean
	@Primary
	ExcessMoneyConditionService excessMoneyConditionService() {
		return new ExcessMoneyConditionService(
				cachedProfileClient(),
				cachedBalanceClient(),
				simpleRateClient(),
				featureServiceClient(),
				BalancesExcessMoneyConfiguration.getExcessMoneyLimitRules(systemOptionService())
		)
	}

	@Bean
	@Primary
	ExcessMoneyTransferService excessMoneyTransferService() {
		return new ExcessMoneyTransferService()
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
	@Qualifier("excess_money_check_pipeline")
	AutoTransferPipeline excessMoneyCheckPipeline() {
		return new ExcessMoneyCheckPipeline()
	}

	@Bean
	@Primary
	@Qualifier("recurring_excess_money_check_pipeline")
	AutoTransferPipeline recurringExcessMoneyCheckPipeline() {
		return new RecurringExcessMoneyCheckPipeline()
	}

	@Bean
	@Primary
	@Qualifier("excess_money_transfer_pipeline")
	AutoTransferPipeline excessMoneyTransferPipeline() {
		return new ExcessMoneyTransferPipeline()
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

	@Bean
	@Primary
	ITasksService mockTwTasksService() {
		return Mockito.mock(ITasksService)
	}

	@Bean
	@Primary
	NotificationServiceSQSClient mockNotificationServiceClient() {
		return Mockito.mock(NotificationServiceSQSClient)
	}

	@Bean
	@Primary
	JapanVerificationServiceClientV2 japanVerificationServiceClientV2() {
		return Mockito.mock(JapanVerificationServiceClientV2)
	}

}
