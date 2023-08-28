package com.transferwise.autotransfer.client.paymentrequest

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.payer.interfaces.PayerValue
import com.transferwise.paymentrequest.client.PaymentRequestClient
import com.transferwise.paymentrequest.interfaces.Amount
import com.transferwise.paymentrequest.interfaces.PaginatedPaymentRequestList
import com.transferwise.paymentrequest.interfaces.PayerSummary
import com.transferwise.paymentrequest.interfaces.PaymentRequestValue
import com.transferwise.paymentrequest.interfaces.ReasonValue
import com.transferwise.paymentrequest.interfaces.query.PaymentRequestQuery
import reactor.core.publisher.Mono

import java.time.Instant

class RestPaymentRequestsClientIntSpec extends BaseIntegrationSpec {
	private PaymentRequestClient paymentRequestClient = Mock(PaymentRequestClient.class)

	private RestPaymentRequestsClient restPaymentRequestsClient

	def setup() {
		restPaymentRequestsClient = new RestPaymentRequestsClient(paymentRequestClient)
	}

	def "fetchLinkedPaymentRequests calls the correct payment-request endpoint"() {
		given:
			def profileId = 1L
			def transferId = 999L
			def linkedPaymentType = "TRANSFER"
			def paymentRequestId = "a915881f-7efc-43d4-b09b-d5031773b768"
			def paymentRequest = new PaymentRequestValue(
					paymentRequestId, new Amount(BigDecimal.valueOf(1000L), SiteCurrency.USD),
					123L, 12L, null, null, null,
					"INVOICE 123", null, new PayerSummary("another-uuid"), null, new ReasonValue("P0802", "Software-Implementierung oder Beratung (inkl. SOFTEX)"),
					null, null, null, null, null, null,
					null, null, null, null, null
			)
			def expectedResponse = new PaginatedPaymentRequestList([paymentRequest], Instant.EPOCH)
			def expectedCommand = PaymentRequestQuery.builder().linkedPaymentId(transferId.toString())
					.linkedPaymentType(linkedPaymentType).build()
		when:
			def response = restPaymentRequestsClient.fetchLinkedPaymentRequests(profileId,
					linkedPaymentType, transferId.toString())
		then:
			1 * paymentRequestClient.fetchPaymentRequests(profileId, expectedCommand) >> Mono.just(expectedResponse)
			noExceptionThrown()
			response.isPresent()
			expectedResponse == response.get()
	}

	def "fetchPayer calls the correct payment-request endpoint"() {
		given:
			def profileId = 1L
			def payerId = UUID.fromString("a915881f-7efc-43d4-b09b-d5031773b768")
			def expectedResponse = new PayerValue(payerId, "MONEY BAGS", null)
		when:
			def response = restPaymentRequestsClient.fetchPayer(profileId, payerId)
		then:
			1 * paymentRequestClient.fetchPayer(profileId, payerId) >> Mono.just(expectedResponse)
			noExceptionThrown()
			response.isPresent()
			expectedResponse == response.get()
	}
}
