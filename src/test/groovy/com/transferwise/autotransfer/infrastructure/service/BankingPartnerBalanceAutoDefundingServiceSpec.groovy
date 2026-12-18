package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.quote.QuoteClient.QuoteResponse
import com.transferwise.autotransfer.client.transfer.PublicTransferClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnerAutoDefundMetrics
import com.transferwise.autotransfer.model.AutoDefundPartnerConfig
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.publictransfer.api.TransferCreationCommand
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v4.BalanceValue
import spock.lang.Specification

class BankingPartnerBalanceAutoDefundingServiceSpec extends Specification {

    private BankingPartnerBalanceAutoDefundingService defundingService
    private BalanceClient balanceClient = Mock()
    private ProfileClient profileClient = Mock()
    private QuoteClient quoteClient = Mock()
    private NotificationService notificationService = Mock()
    private PublicTransferClient publicTransferClient = Mock()
    private PayinServiceClient payinServiceClient = Mock()
    private SessionBalanceFundingToggle sessionBalanceFundingToggle = Mock()
    private PartnerAutoDefundMetrics partnerAutoDefundMetrics = Mock()
    private ISystemOptionService systemOptionService = Mock()

    // Test data
    private static final String PARTNER_ID = "testPartner123"
    private static final UUID INDEMPOTENCY_ID = UUID.randomUUID()
    private static final Long PROFILE_ID = 100L
    private static final Long BALANCE_ID = 200L
    private static final Long RECIPIENT_ID = 300L
    private static final Long TRANSFER_ID = 400L
    private static final Long USER_ID = 500L
    private static final BigDecimal CURRENT_BALANCE = new BigDecimal("1000.00")
    private static final BigDecimal THRESHOLD = new BigDecimal("500.00")
    private static final BigDecimal AMOUNT_TO_DEFUND = new BigDecimal("500.00") // current balance - threshold
    private static final SiteCurrency CURRENCY = SiteCurrency.EUR
    private static final String DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE = "DEFUNDING"

    private AutoDefundPartnerConfig partnerConfig
    private BalanceValue balance
    private BalanceValue balanceBelowThreshold
    private Profile profile
    private QuoteResponse quoteResponse
    private PublicTransferDto transferDto
    private UUID quoteId = UUID.randomUUID()

    def setup() {
        defundingService = new BankingPartnerBalanceAutoDefundingService(
                balanceClient,
                profileClient,
                quoteClient,
                publicTransferClient,
                payinServiceClient,
                sessionBalanceFundingToggle,
                notificationService,
                partnerAutoDefundMetrics,
                systemOptionService
        )

        systemOptionService.getStringValue(SystemOptions.AUTO_DEFUND_PAYMENT_REFERENCE, DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE) >> DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE

        // Create common test objects
        partnerConfig = AutoDefundPartnerConfig.builder()
                .profileId(PROFILE_ID)
                .partnerId(PARTNER_ID)
                .balanceIdToRecipientId([(BALANCE_ID): RECIPIENT_ID])
                .balanceIdToDefundThreshold([(BALANCE_ID): THRESHOLD])
                .balanceIdToDefundCron([(BALANCE_ID): "0 0 * * * 0"])
                .build()

        balance = BalanceHelper.makeBalanceValue(CURRENT_BALANCE, CURRENCY)
        balanceBelowThreshold = BalanceHelper.makeBalanceValue(THRESHOLD, CURRENCY)

        profile = ProfileFactory.aPartnerProfile(PROFILE_ID, USER_ID)

        def sourceMoneyValue = new MoneyValue(AMOUNT_TO_DEFUND, CURRENCY)
        def targetMoneyValue = new MoneyValue(AMOUNT_TO_DEFUND, CURRENCY)
        quoteResponse = QuoteResponseFactory.aQuoteResponse(quoteId.toString(), PROFILE_ID, sourceMoneyValue, targetMoneyValue, new BigDecimal("0.00"))

        transferDto = PublicTransferDto.builder()
                .id(TRANSFER_ID)
                .payinSessionId(UUID.randomUUID().toString())
                .sourceCurrency(CURRENCY.name())
                .targetCurrency(CURRENCY.name())
                .sourceValue(AMOUNT_TO_DEFUND)
                .targetValue(AMOUNT_TO_DEFUND)
                .build()
    }

    def "execute should process defunding successfully when balance is above threshold"() {
        when: "Executing the defunding service"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "Balance and profile should be fetched"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balance)
            1 * profileClient.getProfileById(PROFILE_ID) >> profile

        and: "Quote should be created"
            1 * quoteClient.newQuote(CURRENCY, CURRENCY, AMOUNT_TO_DEFUND, profile) >> quoteResponse

        and: "Transfer should be created with correct parameters"
            1 * publicTransferClient.createTransfer({ cmd ->
                verifyTransferCommand(cmd, quoteId, RECIPIENT_ID, USER_ID, PARTNER_ID)
            }, INDEMPOTENCY_ID) >> transferDto

        and: "Payment should be initiated"
            1 * payinServiceClient.makePayment({
                it.transferId == TRANSFER_ID && it.profileId == PROFILE_ID && it.payinSessionId == transferDto.payinSessionId
            })
    }

    def "execute funds the defunding transfer through the payin session when session funding is enabled"() {
        given:
            def sessionId = transferDto.payinSessionId

        when:
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then:
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balance)
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * quoteClient.newQuote(CURRENCY, CURRENCY, AMOUNT_TO_DEFUND, profile) >> quoteResponse
            1 * publicTransferClient.createTransfer(_, INDEMPOTENCY_ID) >> transferDto
            1 * sessionBalanceFundingToggle.isEnabled(PROFILE_ID) >> true
            1 * payinServiceClient.processBalancePayin({
                it.transferId == TRANSFER_ID && it.profileId == PROFILE_ID && it.payinSessionId == sessionId
            })
            0 * payinServiceClient.makePayment(_)
            1 * partnerAutoDefundMetrics.incrementSuccessfulDefundingCompleted(PARTNER_ID, BALANCE_ID)
    }

    def "execute should not process defunding when balance is below or equal to threshold"() {
        when: "Executing the defunding service with balance at threshold"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "Only getBalance should be called, no further processing"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balanceBelowThreshold)

        and: "No other calls are made"
            0 * profileClient.getProfileById(_)
            0 * quoteClient.newQuote(_, _, _, _)
            0 * publicTransferClient.createTransfer(_, _)
            0 * payinServiceClient.makePayment(_)
            1 * partnerAutoDefundMetrics.incrementUnnecessaryDefundingViaThreshold(PARTNER_ID, BALANCE_ID)
    }

    def "execute should handle balance not found scenario"() {
        when: "Executing with non-existent balance"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "Should throw IllegalStateException"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.empty()
            IllegalStateException e = thrown()
            e.message.contains("Balance not found")
    }

    def "should handle errors during defunding process"() {
        when: "Executing the defunding service"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "Balance and profile should be fetched"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balance)
            1 * profileClient.getProfileById(PROFILE_ID) >> profile

        and: "Quote creation throws an exception"
            1 * quoteClient.newQuote(CURRENCY, CURRENCY, AMOUNT_TO_DEFUND, profile) >> { throw new RuntimeException("Quote creation failed") }

        and: "Should wrap and rethrow the exception"
            IllegalStateException e = thrown()
            e.message.contains("Defunding process failed")
            e.cause.message.contains("Quote creation failed")
            1 * partnerAutoDefundMetrics.incrementDefundFlowFailed(PARTNER_ID, BALANCE_ID)
    }

    private static boolean verifyTransferCommand(TransferCreationCommand cmd, UUID expectedQuoteId,
                                         Long expectedRecipientId, Long expectedUserId, String expectedPartnerId,
                                         String expectedPaymentReference = DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE) {
        return cmd.quoteUuid.toString() == expectedQuoteId.toString() &&
               cmd.recipientId == expectedRecipientId &&
               cmd.userId == expectedUserId &&
               cmd.paymentReference == expectedPaymentReference &&
               cmd.transferMetadata?.clientId == expectedPartnerId
    }

    def "execute should handle profile not found scenario"() {
        when: "Executing with non-existent profile"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "Balance is found but profile is not"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balance)
            1 * profileClient.getProfileById(PROFILE_ID) >> null

        and: "Should throw IllegalStateException"
            IllegalStateException e = thrown()
            1 * partnerAutoDefundMetrics.incrementDefundFlowFailed(PARTNER_ID, BALANCE_ID)
    }

    def "execute should handle transfer creation failure"() {
        when: "Executing the defunding service"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "Balance and profile should be fetched"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balance)
            1 * profileClient.getProfileById(PROFILE_ID) >> profile

        and: "Quote should be created"
            1 * quoteClient.newQuote(CURRENCY, CURRENCY, AMOUNT_TO_DEFUND, profile) >> quoteResponse

        and: "Transfer creation throws an exception"
            1 * publicTransferClient.createTransfer(_, INDEMPOTENCY_ID) >> { throw new RuntimeException("Transfer creation failed") }

        and: "Should wrap and rethrow the exception"
            IllegalStateException e = thrown()
            e.message.contains("Defunding process failed")
            e.cause.message.contains("Transfer creation failed")
            1 * partnerAutoDefundMetrics.incrementDefundFlowFailed(PARTNER_ID, BALANCE_ID)
    }

    def "execute should handle payment initiation failure"() {
        when: "Executing the defunding service"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "Balance and profile should be fetched"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balance)
            1 * profileClient.getProfileById(PROFILE_ID) >> profile

        and: "Quote should be created"
            1 * quoteClient.newQuote(CURRENCY, CURRENCY, AMOUNT_TO_DEFUND, profile) >> quoteResponse

        and: "Transfer should be created"
            1 * publicTransferClient.createTransfer(_, INDEMPOTENCY_ID) >> transferDto

        and: "Payment initiation throws an exception"
            1 * payinServiceClient.makePayment({ it.transferId == TRANSFER_ID }) >> { throw new RuntimeException("Payment initiation failed") }

        and: "Should wrap and rethrow the exception"
            IllegalStateException e = thrown()
            e.message.contains("Defunding process failed")
            e.cause.message.contains("Payment initiation failed")
            1 * partnerAutoDefundMetrics.incrementDefundFlowFailed(PARTNER_ID, BALANCE_ID)
    }

    def "execute should successfully increment metrics when defunding completes"() {
        when: "Executing the defunding service"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "Balance and profile should be fetched"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balance)
            1 * profileClient.getProfileById(PROFILE_ID) >> profile

        and: "Quote should be created"
            1 * quoteClient.newQuote(CURRENCY, CURRENCY, AMOUNT_TO_DEFUND, profile) >> quoteResponse

        and: "Transfer should be created"
            1 * publicTransferClient.createTransfer(_, INDEMPOTENCY_ID) >> transferDto

        and: "Payment should be initiated"
            1 * payinServiceClient.makePayment({ it.transferId == TRANSFER_ID })

        and: "Success metric should be incremented"
            1 * partnerAutoDefundMetrics.incrementSuccessfulDefundingCompleted(PARTNER_ID, BALANCE_ID)
    }

    def "execute should use custom payment reference from system option"() {
        given: "A custom payment reference is configured in system options"
            def customReference = "CUSTOM_TEST_REFERENCE"

        when: "Executing the defunding service"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "System option should be called for payment reference"
            1 * systemOptionService.getStringValue(SystemOptions.AUTO_DEFUND_PAYMENT_REFERENCE, DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE) >> customReference

        and: "Balance and profile should be fetched"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balance)
            1 * profileClient.getProfileById(PROFILE_ID) >> profile

        and: "Quote should be created"
            1 * quoteClient.newQuote(CURRENCY, CURRENCY, AMOUNT_TO_DEFUND, profile) >> quoteResponse

        and: "Transfer should be created with custom payment reference"
            1 * publicTransferClient.createTransfer({ TransferCreationCommand cmd ->
                cmd.paymentReference == customReference
            }, INDEMPOTENCY_ID) >> transferDto

        and: "Payment should be initiated"
            1 * payinServiceClient.makePayment({ it.transferId == TRANSFER_ID })
    }

    def "execute should use default payment reference when system option is empty"() {
        when: "Executing the defunding service"
            defundingService.execute(partnerConfig, INDEMPOTENCY_ID, BALANCE_ID)

        then: "System option should be called and return empty string"
            1 * systemOptionService.getStringValue(SystemOptions.AUTO_DEFUND_PAYMENT_REFERENCE, DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE) >> ""

        and: "Balance and profile should be fetched"
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balance)
            1 * profileClient.getProfileById(PROFILE_ID) >> profile

        and: "Quote should be created"
            1 * quoteClient.newQuote(CURRENCY, CURRENCY, AMOUNT_TO_DEFUND, profile) >> quoteResponse

        and: "Transfer should be created with default payment reference"
            1 * publicTransferClient.createTransfer({ TransferCreationCommand cmd ->
                cmd.paymentReference == DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE
            }, INDEMPOTENCY_ID) >> transferDto

        and: "Payment should be initiated"
            1 * payinServiceClient.makePayment({ it.transferId == TRANSFER_ID })
    }
}
