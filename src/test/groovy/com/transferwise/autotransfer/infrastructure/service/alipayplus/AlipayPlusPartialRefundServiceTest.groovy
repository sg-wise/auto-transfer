package com.transferwise.autotransfer.infrastructure.service.alipayplus

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.PublicTransferClient
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.persistence.model.AlipayPlusPartialRefund
import com.transferwise.autotransfer.persistence.repository.AlipayPlusPartialRefundRepository
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.publictransfer.api.TransferCreationCommand
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import spock.lang.Specification

import java.nio.charset.StandardCharsets

import static com.transferwise.autotransfer.infrastructure.service.alipayplus.AlipayPlusPartialRefundService.ALIPAY_PLUS_PARTIAL_REFUND_NAMESPACE

class AlipayPlusPartialRefundServiceTest extends Specification {

    PublicTransferClient publicTransferClient = Mock()
    QuoteClient quoteClient = Mock()
    AccountDetailsClient accountDetailsClient = Mock()
    AlipayPlusPartialRefundRepository repository = Mock()
    ProfileClient profileClient = Mock()

    AlipayPlusPartialRefundService service

    def setup() {
        service = new AlipayPlusPartialRefundService(
            publicTransferClient, quoteClient, accountDetailsClient, repository, profileClient
        )
    }

    def "createRefundTransfer creates transfer and saves mapping"() {
        given:
            def request = new AlipayPlusPartialRefundRequest(
                123L, BigDecimal.valueOf(100), "USD", "REF-001", "Test Merchant"
            )
            def profile = aProfile(123L, 456L)
            def account = new Account(id: 789L, profileId: 123L)
            def quote = new QuoteClient.QuoteResponse(id: "quote-123", profile: 123L)
            def transfer = new PublicTransferDto(id: 999L)

        when:
            def result = service.createRefundTransfer(request)

        then:
            1 * repository.findByRefundRequestId("REF-001") >> Optional.empty()
            1 * profileClient.getProfileById(123L) >> profile
            1 * accountDetailsClient.createEmptyAccount({ it.name == "Test Merchant" && it.currency == "USD" }) >> account
            1 * quoteClient.newQuoteWithRecipient(SiteCurrency.USD, SiteCurrency.USD, BigDecimal.valueOf(100), profile, null, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> transfer
            1 * repository.save({ it.refundRequestId == "REF-001" && it.refundTransferId == 999L })

            result.refundTransferId() == 999L
    }

    def "createRefundTransfer returns existing mapping when refundRequestId already exists"() {
        given:
            def request = new AlipayPlusPartialRefundRequest(
                123L, BigDecimal.valueOf(100), "USD", "REF-001", "Test Merchant"
            )
            def existingMapping = AlipayPlusPartialRefund.builder()
                .refundRequestId("REF-001")
                .refundTransferId(888L)
                .build()

        when:
            def result = service.createRefundTransfer(request)

        then:
            1 * repository.findByRefundRequestId("REF-001") >> Optional.of(existingMapping)
            0 * profileClient._
            0 * accountDetailsClient._
            0 * quoteClient._
            0 * publicTransferClient._
            0 * repository.save(_)

            result.refundTransferId() == 888L
    }

    def "createRefundTransfer uses deterministic idempotence UUID"() {
        given:
            def request = new AlipayPlusPartialRefundRequest(
                123L, BigDecimal.valueOf(100), "USD", "REF-001", "Test Merchant"
            )
            def expectedUuid = UUID.nameUUIDFromBytes(
                (ALIPAY_PLUS_PARTIAL_REFUND_NAMESPACE + "REF-001").getBytes(StandardCharsets.UTF_8))

        when:
            service.createRefundTransfer(request)

        then:
            1 * repository.findByRefundRequestId(_) >> Optional.empty()
            1 * profileClient.getProfileById(_) >> aProfile(123L, 456L)
            1 * accountDetailsClient.createEmptyAccount(_) >> new Account(id: 789L, profileId: 123L)
            1 * quoteClient.newQuoteWithRecipient(_, _, _, _, _, _, _) >> new QuoteClient.QuoteResponse(id: "q-1", profile: 123L)
            1 * publicTransferClient.createTransfer(_, expectedUuid) >> new PublicTransferDto(id: 999L)
            1 * repository.save(_)
    }

    static aProfile(Long profileId, Long userId) {
        def profile = PersonalProfile.builder().id(profileId).address(AddressFactory.aSingaporeanAddress()).userId(userId).build()
        return profile
    }
}
