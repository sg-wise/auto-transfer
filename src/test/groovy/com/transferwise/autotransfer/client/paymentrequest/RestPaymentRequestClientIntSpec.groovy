package com.transferwise.autotransfer.client.paymentrequest

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.common.mapper.DefaultJsonConverter
import com.transferwise.common.mapper.JsonConverter
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestPaymentRequestClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	private WireMockServer wireMockServer

	private JsonConverter jsonConverter = new DefaultJsonConverter()

	@Autowired
	private RestPaymentRequestClient paymentRequestClient

	private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/payment-request'

	def cleanup() {
		wireMockServer.resetAll()
	}

	def "fetchLinkedPaymentRequests calls the correct payment-request endpoint"() {
		given:
			def transferId = 999L
			def linkedPaymentType = "TRANSFER"
			def expectedResponse = new PaymentRequestClient.PaginatedPaymentRequestList([
			        new PaymentRequestClient.PaymentRequestValue("123", 123L, "ref-123", PaymentRequestClient.PayerSummary.builder().id("333").build())
			])
		and:
			wireMockServer
					.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/acquiring/payment-requests?linkedPaymentType=${linkedPaymentType}&linkedPaymentId=${transferId.toString()}"))
							.willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
		when:
			def response = paymentRequestClient.fetchLinkedPaymentRequests(linkedPaymentType, transferId.toString())
		then:
			noExceptionThrown()
			response.isPresent()
			expectedResponse == response.get()
	}

	def "fetchPayer calls the correct payment-request endpoint"() {
		given:
				def payerId = 999L
				def expectedResponse = PaymentRequestClient.PayerValue.builder().name("MONEY BAGS").build()
		and:
				wireMockServer
						.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/acquiring/payers/${payerId.toString()}"))
								.willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
		when:
				def response = paymentRequestClient.fetchPayer(payerId.toString())
		then:
				noExceptionThrown()
				response.isPresent()
				expectedResponse == response.get()
	}
}
