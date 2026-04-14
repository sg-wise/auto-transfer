package com.transferwise.autotransfer.api

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.publictransfer.api.PublicTransferDto
import org.apache.commons.lang3.RandomStringUtils

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.doReturn

class AlipayPlusPartialRefundControllerSpec extends BaseControllerSpec {

    def "createPartialRefund endpoint returns 200 for apac-partners service"() {
        given:
            def profileId = RandomStringUtils.secure().nextNumeric(10).toLong()
            def profile = ProfileFactory.aProfileWithProperties([id: profileId])
            def recipient = new Account(id: RandomStringUtils.secure().nextNumeric(10).toLong(), profileId: profileId)
            def quote = new QuoteClient.QuoteResponse(id: RandomStringUtils.secure().nextNumeric(10), profile: profileId)
            def transferId = RandomStringUtils.secure().nextNumeric(10).toLong()
            def publicTransferDto = new PublicTransferDto(id: transferId)

            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(recipient).when(accountDetailsClient).getAccount(recipient.id)
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(any(), any(), any(), any(), any(), any(), any())
            doReturn(publicTransferDto).when(publicTransferClient).createTransfer(any(), any())

        expect:
            webTestClient.post()
                .uri("/v1/alipay-plus/partial-refund")
                .bodyValue([
                    profileId: profileId,
                    refundAmount: 100.00,
                    refundCurrency: "USD",
                    refundRequestId: "REF-" + UUID.randomUUID().toString(),
                    recipientId: recipient.id
                ])
                .headers(spiffeAuthMocking.headersFor(Services.APAC_PARTNERS).rest())
                .header("Content-Type", "application/json")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath('refundTransferId').isEqualTo(transferId)
    }

    def "createPartialRefund endpoint returns 403 for forbidden service"() {
        expect:
            webTestClient.post()
                .uri("/v1/alipay-plus/partial-refund")
                .bodyValue([
                    profileId: 1L,
                    refundAmount: 100.00,
                    refundCurrency: "USD",
                    refundRequestId: "REF-123"
                ])
                .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
                .header("Content-Type", "application/json")
                .exchange()
                .expectStatus().isForbidden()
    }

    def "createPartialRefund endpoint returns 403 for backoffice user"() {
        expect:
            webTestClient.post()
                .uri("/v1/alipay-plus/partial-refund")
                .bodyValue([
                    profileId: 1L,
                    refundAmount: 100.00,
                    refundCurrency: "USD",
                    refundRequestId: "REF-123"
                ])
                .headers(getBackofficeHeaders("ROLE_BACS_OPS"))
                .header("Content-Type", "application/json")
                .exchange()
                .expectStatus().isForbidden()
    }
}
