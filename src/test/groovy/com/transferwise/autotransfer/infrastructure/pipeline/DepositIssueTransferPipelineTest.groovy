package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.accountDetails.FakeAccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.bss.BssClient
import com.transferwise.autotransfer.client.depositAccount.DepositAccountClient
import com.transferwise.autotransfer.client.helper.TestConstantsHelper
import com.transferwise.autotransfer.client.notification.NotificationClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.client.quote.FakeQuoteClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.FakeTransferClient
import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.AuthenticationService
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService
import com.transferwise.autotransfer.infrastructure.service.UserTagsService
import com.transferwise.autotransfer.model.CreateMessageCommand
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.transferwise.linking.event.DepositIssueFoundEvent
import com.transferwise.profile.interfaces.Profile
import io.micrometer.core.instrument.MeterRegistry
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_SOURCE_AMOUNT
import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_SOURCE_CURRENCY
import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_TARGET_AMOUNT
import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_TARGET_CURRENCY
import static com.transferwise.fx.payment.SiteCurrency.*
import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_REVIEWER_ID
import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_TRANSFER_ID_11

class DepositIssueTransferPipelineTest extends Specification {

	BalanceClient balanceClient
	AsyncTransferClient asyncTransferClient
	AsyncLinkingClient asyncLinkingClient
	NotificationClient kafkaNotificationClient
	NotificationClient restSelfServiceNotificationClient
	AuthenticationService authenticationService
	UserTagsService userTagsService
	DepositIssueTransferPipeline depositIssueTransferPipeline
	AsiaGatewayClient asiaGatewayClient
	ExcessMoneyConditionService excessMoneyConditionService
	DepositAccountClient depositAccountClient
	MeterRegistry meterRegistry
	BssClient bssClient
	FeatureServiceClient featureServiceClient

	def setup() {
		depositIssueTransferPipeline = new DepositIssueTransferPipeline()

		depositIssueTransferPipeline.quoteClient = new FakeQuoteClient()
		depositIssueTransferPipeline.profileClient = new FakeProfileClient()
		depositIssueTransferPipeline.accountDetailsClient = new FakeAccountDetailsClient()
		depositIssueTransferPipeline.transferClient = new FakeTransferClient()

		balanceClient = Stub(BalanceClient.class)
		depositIssueTransferPipeline.balanceClient = balanceClient
		authenticationService = Stub(AuthenticationService.class)
		depositIssueTransferPipeline.authenticationService = authenticationService
		userTagsService = Stub(UserTagsService.class)
		depositIssueTransferPipeline.userTagsService = userTagsService

		asyncTransferClient = Mock(AsyncTransferClient.class)
		depositIssueTransferPipeline.asyncTransferClient = asyncTransferClient
		asyncLinkingClient = Mock(AsyncLinkingClient.class)
		depositIssueTransferPipeline.asyncLinkingClient = asyncLinkingClient
		kafkaNotificationClient = Mock(NotificationClient.class)
		depositIssueTransferPipeline.kafkaNotificationClient = kafkaNotificationClient
		restSelfServiceNotificationClient = Mock(NotificationClient.class)
		depositIssueTransferPipeline.restSelfServiceNotificationClient = restSelfServiceNotificationClient

		asiaGatewayClient = Mock(AsiaGatewayClient)
		depositIssueTransferPipeline.asiaGatewayClient = asiaGatewayClient
		excessMoneyConditionService = Mock(ExcessMoneyConditionService)
		depositIssueTransferPipeline.excessMoneyConditionService = excessMoneyConditionService
		depositAccountClient = Mock(DepositAccountClient)
		depositIssueTransferPipeline.depositAccountClient = depositAccountClient
		meterRegistry = Mock(MeterRegistry)
		depositIssueTransferPipeline.meterRegistry = meterRegistry
		bssClient = Mock(BssClient)
		depositIssueTransferPipeline.bssClient = bssClient
		featureServiceClient = Mock(FeatureServiceClient)
		depositIssueTransferPipeline.featureServiceClient = featureServiceClient
	}

	def "auto refund amount to sender account when no balance account found"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
			setupFeatureForNotifications(true)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, null, true)
			1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)

			1 * kafkaNotificationClient.sendNotification({
				it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
				it.profileId == TestConstantsHelper.TEST_PROFILE_ID
				it.id
				it.userId == 1L
				it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
				it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
				it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
				it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
			} as CreateMessageCommand)
			0 * restSelfServiceNotificationClient.sendNotification(_, _, _)
	}

	@Unroll
	def "auto refund amount to sender account when credit to balance for #currency is not allowed"(SiteCurrency currency) {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			depositIssueFoundEvent.currency = currency
			setupFeatureForNotifications(true)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			0 * balanceClient.getActiveAccount(_ as Long)
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, currency.name(), depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, null, true)
			1 * asyncTransferClient.publishCancelInitiatedEvent( TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
			1 * kafkaNotificationClient.sendNotification({
				it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
				it.profileId == TestConstantsHelper.TEST_PROFILE_ID
				it.id
				it.userId == 1L
				it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
				it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
				it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
				it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
			} as CreateMessageCommand)
			0 * restSelfServiceNotificationClient.sendNotification(_, _, _)
		where:
			currency << [AED, BDT, CLP, CRC, EGP, HKD, GEL, IDR, ILS, INR, JPY, KES, MXN, LKR, NGN, NPR, MAD, MYR, PEN, PHP, PKR, RUB, THB, UAH, VND, ZAR, CNY, BRL]
	}

	def "auto credit amount to balance account when balance account found"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			depositIssueFoundEvent.setAmount(5.0) // the fee in mock quote response is 1.0
			balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
			setupFeatureForNotifications(true)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, null, true)
			0 * asyncTransferClient.publishCancelInitiatedEvent( TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
			1 * kafkaNotificationClient.sendNotification({
				it.notificationId == depositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE
				it.profileId == TestConstantsHelper.TEST_PROFILE_ID
				it.id
				it.userId == 1L
				it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
				it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
				it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
				it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
			} as CreateMessageCommand)
			0 * restSelfServiceNotificationClient.sendNotification(_, _, _)
	}

	def "auto credit amount to balance account when balance account found and sends notification via REST client when feature is disabled"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			depositIssueFoundEvent.setAmount(5.0) // the fee in mock quote response is 1.0
			balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
			setupFeatureForNotifications(false)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, null, true)
			0 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
			0 * kafkaNotificationClient.sendNotification(_)
			1 * restSelfServiceNotificationClient.sendNotification(depositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE, TEST_TRANSFER_ID_11, TestConstantsHelper.TEST_PROFILE_ID)
	}

	def "auto refund amount to sender account when balance quote fee is higher than 20% of the amount"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			depositIssueFoundEvent.setAmount(4.9) // the fee in mock quote response is 1.0
			balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
			setupFeatureForNotifications(true)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, null, true)
			1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
			1 * kafkaNotificationClient.sendNotification({
				it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
				it.profileId == TestConstantsHelper.TEST_PROFILE_ID
				it.id
				it.userId == 1L
				it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
				it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
				it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
				it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
			} as CreateMessageCommand)
			0 * restSelfServiceNotificationClient.sendNotification(_, _, _)
	}

	def "balanceRecipientId is passed to quote when topup and not passed otherwise"() {
		given:
			def balanceRecipient = AccountFactory.aAccountResponse()
			depositIssueTransferPipeline.quoteClient = Mock(QuoteClient)
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			balanceClient.getActiveAccount(_ as Long) >> Optional.of(balanceRecipient)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * depositIssueTransferPipeline.quoteClient.newQuoteWithRecipient(EUR, EUR, _, _, balanceRecipient.recipientId, QuoteClient.QuoteType.REGULAR, QuoteClient.ConfigurationOverrides.noOverrides()) >> { throw new RuntimeException('balance quote failure') }
			1 * depositIssueTransferPipeline.quoteClient.newQuoteWithRecipient(EUR, EUR, _, _, null, QuoteClient.QuoteType.OPS, QuoteClient.ConfigurationOverrides.noOverrides()) >> { throw new RuntimeException('ops quote failure') }
		    def e = thrown(RuntimeException)
			e.message == 'ops quote failure'
	}

	def "auto refund amount to sender account when balance account found but event is for a batch transfer"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.B_REF_MISMATCH, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
			setupFeatureForNotifications(true)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, null, true)
			1 * asyncTransferClient.publishCancelInitiatedEvent( TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
			1 * kafkaNotificationClient.sendNotification({
				it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
				it.profileId == TestConstantsHelper.TEST_PROFILE_ID
				it.id
				it.userId == 1L
				it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
				it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
				it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
				it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
			} as CreateMessageCommand)
			0 * restSelfServiceNotificationClient.sendNotification(_, _, _)
	}

	def "raise exception when transfer request is manual and no reviewer"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEventNoOrderManual()
			balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
			authenticationService.currentUserId() >> null
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			thrown RuntimeException
	}

	def "raise exception when transfer request is manual and problem with user tag"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEventNoOrderManual()
			balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
			authenticationService.currentUserId() >> TEST_REVIEWER_ID
			userTagsService.hasUserAnyProblematicLossTag(_ as Long) >> true
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			thrown RuntimeException
	}

	def "auto refund amount to sender account when balance account found for manual request"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEventNoOrderManual()
			balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
			authenticationService.currentUserId() >> TEST_REVIEWER_ID
			userTagsService.hasUserAnyProblematicLossTag(_ as Long) >> false
			setupFeatureForNotifications(true)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, TEST_REVIEWER_ID, true)
			0 * asyncTransferClient.publishCancelInitiatedEvent( TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
			1 * kafkaNotificationClient.sendNotification({
				it.notificationId == depositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE
				it.profileId == TestConstantsHelper.TEST_PROFILE_ID
				it.id
				it.userId == 1L
				it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
				it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
				it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
				it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
			} as CreateMessageCommand)
			0 * restSelfServiceNotificationClient.sendNotification(_, _, _)
	}

	def "auto refund amount to sender account when no balance account found and event is for batch"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.B_REF_MISMATCH, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
			setupFeatureForNotifications(true)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, null, true)
			1 * asyncTransferClient.publishCancelInitiatedEvent( TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
			1 * kafkaNotificationClient.sendNotification({
				it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
				it.profileId == TestConstantsHelper.TEST_PROFILE_ID
				it.id
				it.userId == 1L
				it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
				it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
				it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
				it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
			} as CreateMessageCommand)
			0 * restSelfServiceNotificationClient.sendNotification(_, _, _)
	}

	def "autolink ASA based request with remark"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT)
			balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK + depositIssueTransferPipeline.VIA_ASA_REMARK, null, true)
	}

	def "only for BRL the targetCcy is USD, otherwise source"() {
		expect:
			depositIssueTransferPipeline.getTargetCurrency(currency) == (currency == SiteCurrency.BRL ? SiteCurrency.USD : currency)
		where:
			currency << SiteCurrency.values()
	}

	def "forced refund for Singaporean customers with balance but without excess account"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
			setupFeatureForNotifications(true)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * excessMoneyConditionService.isApplicable(_ as Profile) >> true
			1 * asiaGatewayClient.getExcessMoneyAccount(_ as Long) >> null
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, null, true)
			1 * asyncTransferClient.publishCancelInitiatedEvent( TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
			1 * kafkaNotificationClient.sendNotification({
				it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
				it.profileId == TestConstantsHelper.TEST_PROFILE_ID
				it.id
				it.userId == 1L
				it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
				it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
				it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
				it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
			} as CreateMessageCommand)
			0 * restSelfServiceNotificationClient.sendNotification(_, _, _)
	}

	def "topup for Singaporean customers with balance and excess account"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
			setupFeatureForNotifications(true)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * excessMoneyConditionService.isApplicable(_ as Profile) >> true
			1 * asiaGatewayClient.getExcessMoneyAccount(_ as Long) >> Mock(ExcessMoneyAccountModel)
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, null, true)
			0 * asyncTransferClient.publishCancelInitiatedEvent( TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
			1 * kafkaNotificationClient.sendNotification({
				it.notificationId == depositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE
				it.profileId == TestConstantsHelper.TEST_PROFILE_ID
				it.id
				it.userId == 1L
				it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
				it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
				it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
				it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
			} as CreateMessageCommand)
			0 * restSelfServiceNotificationClient.sendNotification(_, _, _)
	}


	def "balance fallback creates a balance topup"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.BALANCE_FALLBACK, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
			depositAccountClient.hasActiveBalanceDetails(_ as Long, _ as SiteCurrency) >> true
			bssClient.getReference(_ as Long) >> Optional.of("HELLOWORLD")
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, DepositIssueTransferPipeline.BALANCE_TOPUP_REMARK, null, true)
			1 * meterRegistry.counter("DepositIssueTransferPipeline.BalanceFallback")
			0 * kafkaNotificationClient.sendNotification(_)
			0 * restSelfServiceNotificationClient.sendNotification(_)

	}

	def "balance fallback does not create a balance topup when balance details not found"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.BALANCE_FALLBACK, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
			balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
			depositAccountClient.hasActiveBalanceDetails(_ as Long, _ as SiteCurrency) >> false
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 0L)
		then:
			0 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, DepositIssueTransferPipeline.BALANCE_TOPUP_REMARK, null, true)
			1 * meterRegistry.counter("DepositIssueTransferPipeline.BalanceFallbackSkip")
			0 * kafkaNotificationClient.sendNotification(_)
			0 * restSelfServiceNotificationClient.sendNotification(_)
	}

	def "silent fail for the 5th retry"() {
		given:
			DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
		when:
			depositIssueTransferPipeline.process(depositIssueFoundEvent, depositIssueFoundEvent.eventId, 5L)
		then:
			0 * excessMoneyConditionService.isApplicable(_ as Profile)
	}

	def setupFeatureForNotifications(boolean enabled) {
		featureServiceClient.isEnabled(depositIssueTransferPipeline.NOTIFICATIONS_VIA_KAFKA_FEATURE) >> enabled
	}
}
