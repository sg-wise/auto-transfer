package com.transferwise.autotransfer.integration


import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.accountDetails.AccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.config.TestServiceConfiguration
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyTransferPipeline
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.balance.api.vo.v2.BalanceWithBankDetailsValue
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.tasks.ITasksService
import ee.tw.rate.api.SimpleRateClient
import ee.tw.rate.api.impl.ImmutableSimpleRate
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_RECIPIENT_ID
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.reset
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

@Configuration
@ContextConfiguration
@Import(TestServiceConfiguration)
class ExcessMoneyTransferPipelineIntegrationTest extends Specification {

	@Autowired
	@Qualifier("excess_money_transfer_pipeline")
	ExcessMoneyTransferPipeline excessMoneyTransferPipeline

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
	AccountDetailsClient accountDetailsClientSpy

	@Autowired
	QuoteClient quoteClientSpy

	@Autowired
	TransferClient transferClientSpy

	@Autowired
	PayinServiceClient payinServiceClientSpy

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
			def profile = aMalaysianProfile(depositEvent.getProfileId())
			def excessMoneyRefundDetail = aExcessMoneyRefundAccount(depositEvent.profileId)
			def excessMoneyRefundRecipient = aExcessMoneyRefundRecipient(excessMoneyRefundDetail.recipientId)
		and:
			doReturn(profile).when(profileClientSpy).getProfileById(eq(profile.id))
			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq("myr_mys_license_profiles"), eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq(ExcessMoneyTransferService.EXCESS_MONEY_FEATURE), any())
			doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClientSpy).getActiveAccount(depositEvent.getProfileId())
			doReturn(new ImmutableSimpleRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.MYR), eq(SiteCurrency.MYR))
			doReturn(new ImmutableSimpleRate(SiteCurrency.GBP, SiteCurrency.MYR, 0.20, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.MYR), eq(SiteCurrency.GBP))
		and: "having excess recipient details"
			doReturn(excessMoneyRefundDetail).when(asiaGatewayClientSpy).getExcessMoneyAccount(depositEvent.getProfileId())
			doReturn(excessMoneyRefundRecipient).when(accountDetailsClientSpy).getAccount(eq(excessMoneyRefundDetail.recipientId))
		and: "refund quote"
			doReturn(aQuote(profile.id, new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.GBP), new MoneyValue(BigDecimal.valueOf(4999), SiteCurrency.MYR), 1.23)).when(quoteClientSpy).newQuote(
					eq(depositEvent.source.amount.currency),
					eq(SiteCurrency.findByCode(excessMoneyRefundRecipient.currency)),
					eq(new BigDecimal("1000.00")),
					eq(profile)
			)
		and: "best refund quote MYR-to-MYR"
			doReturn(aQuote(profile.id, new MoneyValue(BigDecimal.valueOf(5000), SiteCurrency.MYR), new MoneyValue(BigDecimal.valueOf(4999), SiteCurrency.MYR), 1.23)).when(quoteClientSpy).newQuote(
					any(), any(), any(), any()
			)

		and: "refund transfer is created & funded"
			doReturn(9999L).when(transferClientSpy).createTransfer(any(), any(), any(), any(), any(), any())
			doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClientSpy).makePayment(eq(9999L))

		when:
			excessMoneyTransferPipeline.process(depositEvent, UUID.randomUUID(), 0L)

		and: "verify transfer was created & funded"
			verify(transferClientSpy, times(1)).createTransfer(any(), any(), any(), any(), any(), any())
			verify(payinServiceClientSpy, times(1)).makePayment(eq(9999L))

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

	def aExcessMoneyRefundRecipient(recipientId) {
		return new Account(id: recipientId, creatorId: 1L, currency: SiteCurrency.MYR.name())
	}

	def aExcessBalanceAccountResponse() {
		AccountResponse.builder()
			.balances([
			        new BalanceWithBankDetailsValue(amount: new MoneyValue(BigDecimal.valueOf(25000), SiteCurrency.MYR))
			])
		.build()
	}

	def aQuote(profileId, source, target, fee) {
		QuoteResponseFactory.aQuoteResponse(
				1L,
				profileId,
				source,
				target,
				fee
		)
	}

	def aExcessMoneyRefundAccount(profileId) {
		new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: TEST_RECIPIENT_ID)
	}
}
