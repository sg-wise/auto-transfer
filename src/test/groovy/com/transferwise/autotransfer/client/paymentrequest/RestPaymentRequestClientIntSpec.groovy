package com.transferwise.autotransfer.client.paymentrequest

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.common.mapper.DefaultJsonConverter
import com.transferwise.common.mapper.JsonConverter
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.web.client.RestTemplate
import spock.lang.Unroll

import static com.github.tomakehurst.wiremock.client.WireMock.get
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestPaymentRequestClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	@Qualifier("paymentRequestRestTemplate")
	private RestTemplate restTemplate

	@Autowired
	private WireMockServer wireMockServer

	private JsonConverter jsonConverter = new DefaultJsonConverter()

	private PaymentRequestClient paymentRequestClient

	private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/payment-request'

	def setup() {
		paymentRequestClient = new RestPaymentRequestClient(
				restTemplate,
		)
	}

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
					.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/acquiring/payment-requests?linkedPaymentType=${linkedPaymentType}&linkedPaymentId=${transferId.toString()}&status=COMPLETED"))
							.willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
		when:
			def response = paymentRequestClient.fetchLinkedPaymentRequestsByStatus(linkedPaymentType, transferId.toString(), PaymentRequestClient.Status.COMPLETED)
		then:
			noExceptionThrown()
			response.isPresent()
			expectedResponse == response.get()
	}

	def "fetchPayer calls the correct payment-request endpoint"() {
		given:
				def payerId = 999L
				def expectedResponse = PaymentRequestClient.PayerValue.builder().id(UUID.randomUUID()).name("MONEY BAGS").address("la la land").build()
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
