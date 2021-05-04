package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.config.TestServiceConfiguration
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.pipeline.RecurringExcessMoneyCheckPipeline
import com.transferwise.autotransfer.tasks.PipelineTaskScheduledRetryException
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.balance.api.vo.v2.BalanceWithBankDetailsValue
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.notifications.apiclient.clients.sqs.NotificationServiceSQSClient
import com.transferwise.notifications.interfaces.command.message.CreateMessageCommand
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.tasks.ITasksService
import ee.tw.rate.api.SimpleRateClient
import ee.tw.rate.api.impl.ImmutableSimpleRate
import org.mockito.ArgumentCaptor
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_RECIPIENT_ID

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.argThat
import static org.mockito.ArgumentMatchers.eq

import static org.mockito.Mockito.doReturn

import static org.mockito.Mockito.reset

import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

@Configuration
@ContextConfiguration
@Import(TestServiceConfiguration)
class RecurringExcessMoneyCheckIntegrationTest extends Specification {

	@Autowired
	@Qualifier("recurring_excess_money_check_pipeline")
	RecurringExcessMoneyCheckPipeline pipeline

	@Autowired
	@Qualifier("cached")
	ProfileClient profileClientSpy

	@Autowired
	@Qualifier("cached")
	BalanceClient balanceClientSpy

	@Autowired
	FeatureServiceClient featureServiceClientMock

	@Autowired
	SimpleRateClient simpleRateClientSpy

	@Autowired
	AsiaGatewayClient asiaGatewayClientSpy

	@Autowired
	ITasksService tasksService

	@Autowired
	NotificationServiceSQSClient notificationServiceSQSClient

	def cleanup() {
		reset(profileClientSpy)
		reset(balanceClientSpy)
		reset(featureServiceClientMock)
		reset(simpleRateClientSpy)
		reset(asiaGatewayClientSpy)
		reset(tasksService)
		reset(notificationServiceSQSClient)
	}

	def "Verify full pipeline for a deposit event" () {
		given:
			def depositEvent = EventFactory.aDepositEvent()
			depositEvent.setCreationTime(Instant.parse("2021-02-19T10:01:00Z"))
			Instant now = Instant.parse("2021-02-20T10:00:00Z")
			ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
		and:
			doReturn(aJapaneseProfile(depositEvent.getProfileId())).when(profileClientSpy).getProfileById(eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq("jpn_profiles_with_type1_balance_limit"), eq(depositEvent.getProfileId()))
			doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClientSpy).getActiveAccount(depositEvent.getProfileId())
			doReturn(new ImmutableSimpleRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.JPY), eq(SiteCurrency.JPY))
			doReturn(new ImmutableSimpleRate(SiteCurrency.AUD, SiteCurrency.JPY, 2.0, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.AUD), eq(SiteCurrency.JPY))
			doReturn(new ImmutableSimpleRate(SiteCurrency.JPY, SiteCurrency.GBP, 0.1, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.JPY), eq(SiteCurrency.GBP))
			doReturn(new ImmutableSimpleRate(SiteCurrency.GBP, SiteCurrency.JPY, 10, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.GBP), eq(SiteCurrency.JPY))
			doReturn(aExcessMoneyRefundAccount(depositEvent.profileId)).when(asiaGatewayClientSpy).getExcessMoneyAccount(depositEvent.getProfileId())
		when:
			boolean exceptionThrown = false
			try {
				pipeline.process(depositEvent, UUID.randomUUID(), 0L)
			} catch (PipelineTaskScheduledRetryException e) {
				exceptionThrown = true
			} finally {
				// Our application exception is asserted this way because we need a noExceptionThrown() block at the end to catch Mockito's argument match exceptions
				assert exceptionThrown
			}
		and:
			verify(tasksService, times(0)).addTask(argThat { arg -> arg.type == TaskType.EXCESS_MONEY_TRANSFER.name() })
		and:
			ArgumentCaptor<CreateMessageCommand> argument = ArgumentCaptor.forClass(CreateMessageCommand.class);
			verify(notificationServiceSQSClient, times(1)).createMessage(argument.capture())
			CreateMessageCommand command = argument.getValue();
			assert command.getNotificationId() == "balance-limit-exceed-add-recipient"
			Map<String, Object> expectedEmailPayload = [excessAmount: [amount: 10002, currency: "JPY"], country: "jpn", days: 30, allowanceAmount: [amount: 1000000, currency: "JPY"], externalAccountSetup: true]
			assert command.getPayload() == expectedEmailPayload
		then:
			noExceptionThrown()
	}

	def "Verify full pipeline for an account that's over the threshold beyond the buffer period" () {
		given:
			def depositEvent = EventFactory.aDepositEvent()
			depositEvent.setCreationTime(Instant.parse("2021-01-21T09:59:00Z"))
			Instant now = Instant.parse("2021-02-20T10:00:00Z")
			ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
		and:
			doReturn(aJapaneseProfile(depositEvent.getProfileId())).when(profileClientSpy).getProfileById(eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq("jpn_profiles_with_type1_balance_limit"), eq(depositEvent.getProfileId()))
			doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClientSpy).getActiveAccount(depositEvent.getProfileId())
			doReturn(new ImmutableSimpleRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.JPY), eq(SiteCurrency.JPY))
			doReturn(new ImmutableSimpleRate(SiteCurrency.AUD, SiteCurrency.JPY, 2.0, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.AUD), eq(SiteCurrency.JPY))
			doReturn(new ImmutableSimpleRate(SiteCurrency.JPY, SiteCurrency.GBP, 0.1, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.JPY), eq(SiteCurrency.GBP))
			doReturn(aExcessMoneyRefundAccount(depositEvent.profileId)).when(asiaGatewayClientSpy).getExcessMoneyAccount(depositEvent.getProfileId())
		when:
			pipeline.process(depositEvent, UUID.randomUUID(), 0L)
		and:
			verify(tasksService, times(1)).addTask(argThat{arg -> arg.data == depositEvent && arg.runAfterTime == now.atZone(ZoneId.of("Asia/Tokyo")) && arg.type == TaskType.EXCESS_MONEY_TRANSFER.name()})
		and:
			verify(notificationServiceSQSClient, times(0)).createMessage(argThat{arg -> arg.notificationId == "balance-limit-exceed-add-recipient"})
		then:
			noExceptionThrown()
	}

	def aJapaneseProfile(profileId) {
		PersonalProfile.builder()
				.id(profileId)
				.userId(1L)
				.address(AddressFactory.aJapaneseAddress())
				.email("jane.doe@example.com")
				.firstName("Jane")
				.lastName("Doe")
				.build();
	}

	def aExcessBalanceAccountResponse() {
		AccountResponse.builder()
				.balances([
						new BalanceWithBankDetailsValue(amount: new MoneyValue(BigDecimal.valueOf(900_000), SiteCurrency.JPY)),
						new BalanceWithBankDetailsValue(amount: new MoneyValue(BigDecimal.valueOf(50_000.6), SiteCurrency.AUD))
				])
				.build()
	}

	def aExcessMoneyRefundAccount(profileId) {
		new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: TEST_RECIPIENT_ID)
	}
}
