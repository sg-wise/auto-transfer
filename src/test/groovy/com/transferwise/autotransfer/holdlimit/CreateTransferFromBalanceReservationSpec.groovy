package com.transferwise.autotransfer.holdlimit

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.PublicTransferClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.payin.interfaces.balance.ReservedBalancePayinRequest
import com.transferwise.profile.interfaces.Profile
import com.transferwise.publictransfer.api.TransferAttribute
import com.transferwise.transfer.api.entity.ExternalReferenceDto
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.TransferFactory.aTransfer

class CreateTransferFromBalanceReservationSpec extends Specification {

    private static final String PAYMENT_REFERENCE = "Excess money"

    AccountDetailsClient accountDetailsClient = Mock()
    QuoteClient quoteClient = Mock()
    ProfileService profileService = Mock()
    PublicTransferClient publicTransferClient = Mock()
    PayinServiceClient payinServiceClient = Mock()
    TransferClient transferClient = Mock()
    BalanceClient balanceClient = Mock()
    CreateTransferFromBalanceReservation createTransferFromBalanceReservation

    def setup() {
        createTransferFromBalanceReservation = new CreateTransferFromBalanceReservation(
            accountDetailsClient,
            quoteClient,
            profileService,
            publicTransferClient,
            payinServiceClient,
            transferClient,
            balanceClient
        )
    }

    def "execute creates transfer and pays with balance reservation"() {
        given:
            def profileId = 1L
            def recipientId = 2L
            def balanceReservationId = 3L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def quoteId = "quote-100"
            def transferId = 123L
            def idempotenceId = UUID.randomUUID()
            def payinSessionId = "payin-session-100"
            Profile profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).build()
            Account recipientAccount = AccountFactory.anAccount(profileId, currency)
            def reservation = BalanceTestFactory.aWithdrawalResponse(amount, currency, balanceReservationId)
            def quote = QuoteResponseFactory.aQuoteResponse(
                quoteId,
                profileId,
                new MoneyValue(amount, currency),
                new MoneyValue(amount, currency),
                BigDecimal.ZERO
            )
            def transfer = aTransfer(
                quoteId,
                currency,
                currency,
                profileId,
                null,
                recipientId,
                Set.of(new ExternalReferenceDto("PAYIN_SESSION_ID", payinSessionId))
            )
            transfer.id = transferId

        when:
            def result = createTransferFromBalanceReservation.execute(profileId, recipientId, balanceReservationId, idempotenceId)

        then:
            1 * balanceClient.getBalanceReservation(balanceReservationId) >> reservation
            1 * accountDetailsClient.getAccount(recipientId) >> recipientAccount
            1 * profileService.getProfileById(profileId) >> profile
            1 * quoteClient.newQuote(currency, currency, amount, profile, { QuoteClient.ConfigurationOverrides overrides ->
                !overrides.hasAmountLimits && overrides.payInMethod == "BALANCE"
            }) >> quote
            1 * publicTransferClient.createTransfer(
                quote,
                recipientId,
                profile.userId,
                PAYMENT_REFERENCE,
                PAYMENT_REFERENCE,
                _,
                idempotenceId
            ) >> { args ->
                List<TransferAttribute> attributes = args[5] as List<TransferAttribute>
                assert attributes*.type == [TransferAttributeType.INITIATION_FLOW.name(), TransferAttributeType.USER_CANCELLATION.name()]
                assert attributes*.value == [TransferAttributeValue.EXCESS_BALANCE_REFUND.name(), TransferAttributeValue.FORBIDDEN.name()]
                transferId
            }
            1 * transferClient.findById(transferId) >> Optional.of(transfer)
            1 * payinServiceClient.processReservedBalancePayin(profileId, { ReservedBalancePayinRequest request ->
                request.payinSessionId == payinSessionId && request.balanceTransactionId == balanceReservationId
            })
            result.transferId() == transferId
    }

    def "execute fails when recipient account is missing"() {
        given:
            def profileId = 1L
            def recipientId = 2L
            def balanceReservationId = 3L
            def reservation = BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.MYR, balanceReservationId)

        when:
            createTransferFromBalanceReservation.execute(profileId, recipientId, balanceReservationId, UUID.randomUUID())

        then:
            1 * balanceClient.getBalanceReservation(balanceReservationId) >> reservation
            1 * accountDetailsClient.getAccount(recipientId) >> null
            0 * publicTransferClient.createTransfer(_, _, _, _, _, _, _)
            0 * payinServiceClient.processReservedBalancePayin(_, _)
            thrown(IllegalStateException)
    }
}
