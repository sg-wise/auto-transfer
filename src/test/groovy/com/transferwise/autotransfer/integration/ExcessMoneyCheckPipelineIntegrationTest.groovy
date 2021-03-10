package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.config.TestServiceConfiguration
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.balance.api.event.v1.StepEvent
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.balance.api.vo.v2.BalanceWithBankDetailsValue
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.tasks.ITasksService
import ee.tw.rate.api.SimpleRateClient
import ee.tw.rate.api.impl.ImmutableSimpleRate
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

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
class ExcessMoneyCheckPipelineIntegrationTest extends Specification {

	@Autowired
	@Qualifier("excess_money_check_pipeline")
	ExcessMoneyCheckPipeline excessMoneyCheckPipeline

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

	def cleanup() {
		reset(profileClientSpy)
		reset(balanceClientSpy)
		reset(featureServiceClientMock)
		reset(simpleRateClientSpy)
		reset(asiaGatewayClientSpy)
		reset(tasksService)
	}

	def "Verify full pipeline for a deposit event" () {
		given:
			def depositEvent = EventFactory.aDepositEvent()
		and:
			doReturn(aMalaysianProfile(depositEvent.getProfileId())).when(profileClientSpy).getProfileById(eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq("myr_mys_license_profiles"), eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq(ExcessMoneyTransferService.EXCESS_MONEY_FEATURE), any())
			doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClientSpy).getActiveAccount(depositEvent.getProfileId())
			doReturn(new ImmutableSimpleRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.MYR), eq(SiteCurrency.MYR))
			doReturn(new ImmutableSimpleRate(SiteCurrency.GBP, SiteCurrency.MYR, 0.20, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.MYR), eq(SiteCurrency.GBP))
			doReturn(aExcessMoneyRefundAccount(depositEvent.profileId)).when(asiaGatewayClientSpy).getExcessMoneyAccount(depositEvent.getProfileId())
		when:
			excessMoneyCheckPipeline.process(depositEvent, UUID.randomUUID(), 0L)
		and:
			verify(tasksService, times(1)).addTask(argThat{arg -> arg.data == depositEvent && arg.runAfterTime != null && arg.type == TaskType.EXCESS_MONEY_TRANSFER.name()})
		and:
			verify(tasksService, times(0)).addTask(argThat{arg -> arg.type == TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name()})
		then:
			noExceptionThrown()
	}

	def "Verify missing external account task is setup if refunding account hasn't been set up by CST" () {
		given:
			def depositEvent = EventFactory.aDepositEvent()
		and:
			doReturn(aMalaysianProfile(depositEvent.getProfileId())).when(profileClientSpy).getProfileById(eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq("myr_mys_license_profiles"), eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq(ExcessMoneyTransferService.EXCESS_MONEY_FEATURE), any())
			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq(ExcessMoneyCheckPipeline.MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE), any())
			doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClientSpy).getActiveAccount(depositEvent.getProfileId())
			doReturn(new ImmutableSimpleRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.MYR), eq(SiteCurrency.MYR))
			doReturn(new ImmutableSimpleRate(SiteCurrency.GBP, SiteCurrency.MYR, 0.20, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.MYR), eq(SiteCurrency.GBP))
		and: "refund recipient has not been created"
			doReturn(null).when(asiaGatewayClientSpy).getExcessMoneyAccount(any())
		when:
			excessMoneyCheckPipeline.process(depositEvent, UUID.randomUUID(), 0L)

		and: "excess money transfer task wasnt set up"
			verify(tasksService, times(0)).addTask(argThat{arg -> arg.type == TaskType.EXCESS_MONEY_TRANSFER.name()})
		and: "missing external account task was set up"
			verify(tasksService, times(1)).addTask(argThat{arg -> arg.data == depositEvent && arg.runAfterTime != null && arg.type == TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name()})

		then:
			noExceptionThrown()
	}

	def aMalaysianProfile(profileId) {
		PersonalProfile.builder()
				.id(profileId)
				.userId(1L)
				.address(AddressFactory.aMalaysianAddress())
				.email("jane.doe@example.com")
				.firstName("Jane")
				.lastName("Doe")
				.build();
	}

	def aExcessBalanceAccountResponse() {
		AccountResponse.builder()
			.balances([
			        new BalanceWithBankDetailsValue(amount: new MoneyValue(BigDecimal.valueOf(25000), SiteCurrency.MYR))
			])
		.build()
	}

	def aExcessMoneyRefundAccount(profileId) {
		new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: TEST_RECIPIENT_ID)
	}
}
