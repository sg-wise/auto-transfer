package com.transferwise.autotransfer.integration

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.MissingExcessMoneyRecipientNotificationEvent
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.profile.interfaces.PersonalProfile
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v2.BalanceWithBankDetailsValue

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_RECIPIENT_ID
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class ExcessMoneyCheckPipelineIntegrationTest extends BaseIntegrationSpec {
	def BALANCE_QUERY = new BalancesQuery(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS), false)

	def "Verify full pipeline for a deposit event" () {
		given:
			def depositEvent = EventFactory.aDepositEvent()
			def profile = aMalaysianProfile(depositEvent.getProfileId())
			def excessMoneyRefundDetail = aExcessMoneyRefundAccount(depositEvent.profileId)
			def excessMoneyRefundRecipient = aExcessMoneyRefundRecipient(excessMoneyRefundDetail.recipientId)

		and:
			rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
			rateClient.addRate(SiteCurrency.GBP, SiteCurrency.MYR, 5)
			doReturn(profile).when(profileClient).getProfileById(eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClient).isEnabledForProfile(eq("myr_mys_license_profiles"), eq(depositEvent.getProfileId()))
			doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClient).getActiveAccount(eq(depositEvent.getProfileId()))
			doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(depositEvent.getProfileId()), eq(BALANCE_QUERY))
		and: "having excess recipient details"
			doReturn(aExcessMoneyRefundAccount(depositEvent.profileId)).when(asiaGatewayClient).getExcessMoneyAccount(eq(depositEvent.getProfileId()))
			doReturn(excessMoneyRefundRecipient).when(accountDetailsClient).getAccount(eq(excessMoneyRefundDetail.recipientId))
		and: "refund quote"
			doReturn(aQuote(profile.id,
					new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.GBP),
					new MoneyValue(BigDecimal.valueOf(4999),
					SiteCurrency.MYR), 1.23)
			).when(quoteClient).newQuote(
					eq(depositEvent.source.amount.currency),
					eq(SiteCurrency.findByCode(excessMoneyRefundRecipient.currency)),
					eq(new BigDecimal("1000.00")),
					eq(profile)
			)
		and: "best refund quote MYR-to-MYR"
			doReturn(
					aQuote(profile.id, new MoneyValue(BigDecimal.valueOf(5000), SiteCurrency.MYR),
					new MoneyValue(BigDecimal.valueOf(4999), SiteCurrency.MYR), 1.23)
			).when(quoteClient).newQuote(
					any(), any(), any(), any(), any()
			)
		and: "refund transfer is created & funded"
			doReturn(9999L).when(publicTransferClient).createTransfer(any(), any(), any(), any(), any(), any(), any())
			doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(eq(9999L))
		when:
			testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

		and: "excess money transfer task completes successfully"
			testTaskHelper.waitForTaskToFinish(TaskType.EXCESS_MONEY_TRANSFER.name(), null, 20)

		and: "verify transfer was created & funded"
			verify(publicTransferClient, times(1)).createTransfer(any(), any(), any(), any(), any(), any(), any())
			verify(payinServiceClient, times(1)).makePayment(eq(9999L))

		then:
			noExceptionThrown()
	}

	def "Verify missing external account task is setup if refunding account hasn't been set up by CST" () {
		given:
			def depositEvent = EventFactory.aDepositEvent()
		and:
			rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
			rateClient.addRate(SiteCurrency.GBP, SiteCurrency.MYR, 1.0)
			doReturn(aMalaysianProfile(depositEvent.getProfileId())).when(profileClient).getProfileById(eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClient).isEnabledForProfile(eq("myr_mys_license_profiles"), eq(depositEvent.getProfileId()))
			doReturn(true).when(featureServiceClient).isEnabledForProfile(eq(ExcessMoneyCheckPipeline.MISSING_EXTERNAL_ACCOUNT_EMAIL_NOTIFICATION_FEATURE), eq(depositEvent.getProfileId()))
			doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClient).getActiveAccount(depositEvent.getProfileId())
			doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(depositEvent.getProfileId()), eq(BALANCE_QUERY))
		and: "refund recipient has not been created"
			doReturn(null).when(asiaGatewayClient).getExcessMoneyAccount(anyLong())
		when:
			testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

		and: "missing external account task was set up"
			def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name(), null, 10)
		then:
			noExceptionThrown()
			tasks
			tasks[0].getData() == jsonConverter.fromObjectToBytes(new MissingExcessMoneyRecipientNotificationEvent(depositEvent.getProfileId(), depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency()))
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

	def balanceValuesListResponse() {
		[BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000), SiteCurrency.MYR, true, true)]
	}

	def aExcessMoneyRefundAccount(profileId) {
		new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: TEST_RECIPIENT_ID)
	}

	def aExcessMoneyRefundRecipient(recipientId) {
		return new Account(id: recipientId, creatorId: 1L, currency: SiteCurrency.MYR.name())
	}

	def aQuote(profileId, source, target, fee) {
		QuoteResponseFactory.aQuoteResponse(
				"quote-1",
				profileId,
				source,
				target,
				fee
		)
	}
}
