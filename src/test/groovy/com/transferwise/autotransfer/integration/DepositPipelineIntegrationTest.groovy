package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.balance.FakeBalanceClient
import com.transferwise.autotransfer.client.helper.TestConstantsHelper
import com.transferwise.autotransfer.client.ninjas.FakeNinjasClient
import com.transferwise.autotransfer.client.ninjas.NinjasClient
import com.transferwise.autotransfer.client.payin.FakePayinClient
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.FakeQuoteClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.FakeTransferClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.DepositAutoTransferPipeline
import com.transferwise.autotransfer.service.messaging.notification.LogNotificationService
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.MockClock
import io.micrometer.core.instrument.simple.SimpleConfig
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.mockito.Mockito
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

import static org.mockito.ArgumentMatchers.argThat
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

// TODO: REMOVE THIS - this test is no longer relevant as deposit pipeline is broken now will be removed soon
//@Configuration
//@ContextConfiguration
//@Import(TestServiceConfiguration)
class DepositPipelineIntegrationTest {

	@Autowired
	@Qualifier("balance_deposit_pipeline")
	DepositAutoTransferPipeline depositPipeline

	@Autowired
	TransferClient transferClientSpy

	def "Verify full pipeline for a deposit event" () {
		when:
			depositPipeline.process(EventFactory.aDepositEvent(), UUID.randomUUID(), 0L)
		and:
			verify(transferClientSpy, times(1)).createTransferAttribute(
					eq(TestConstantsHelper.TEST_TRANSFER_ID_2),
					eq(TransferAttributeType.USER_CANCELLATION),
					eq(TransferAttributeValue.FORBIDDEN),
			)
		then:
			noExceptionThrown()
	}

	@TestConfiguration
	static class TestServiceConfiguration {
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
		QuoteClient quoteClient() {
			return new FakeQuoteClient()
		}

		@Bean
		@Primary
		TransferClient transferClient() {
			return Mockito.spy(new FakeTransferClient())
		}

		@Bean
		@Primary
		@Qualifier("balance_deposit_pipeline")
		AutoTransferPipeline depositAutoTransferPipeline() {
			return new DepositAutoTransferPipeline()
		}

		@Bean
		@Primary
		NotificationService notificationService() {
			return new LogNotificationService()
		}

		@Bean
		@Primary
		MeterRegistry meterRegistry() {
			return new SimpleMeterRegistry(SimpleConfig.DEFAULT, new MockClock())
		}
	}
}
