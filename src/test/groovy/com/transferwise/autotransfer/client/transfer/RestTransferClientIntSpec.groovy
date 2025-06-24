package com.transferwise.autotransfer.client.transfer

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestTransferClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	private WireMockServer wireMockServer

	@Autowired
	private RestTransferClient transferClient

	private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/transfer-service'

	def cleanup() {
		wireMockServer.resetAll()
	}

	def "cancelTransfer calls correct endpoint to cancel transfer"() {
		given:
			def transferId = 99L
			def transfer = aTransferDto(transferId)
		and:
			wireMockServer
					.stubFor(put(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/event/TransferService.in.cancelInitiated"))
							.withRequestBody(equalToJson("""
							{
								"transferId": ${transferId},
								"actor": "auto-transfer",
								"refundRecipientId": null,
								"stateChangeReason": null,
								"uuid": null
							}
							""".toString().trim()))
							.willReturn(okForContentType(APPLICATION_JSON_VALUE, """{ "transferId": 99, "newState": "CANCEL_INITIATED"}""")))

		when: "transfer is cancelled"
			def result = transferClient.cancelTransfer(transferId)
		then:
			result.transferId == 99L
			result.newState == "CANCEL_INITIATED"
	}

	def "findById calls correct endpoint and returns correct response"() {
		given:
			def transferId = 99L
			def transfer = aTransferDto(transferId)
			def jsonResponse = jsonConverter.fromObject(transfer)

		when: "transfer is returned"
			wireMockServer
					.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/transfers/${transferId}"))
							.willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonResponse)))
		and:
			def response = transferClient.findById(transferId)
		then:
			response.isPresent()
			response.get() == transfer

		when: "404 response is returned"
			wireMockServer
					.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/transfers/${transferId}"))
							.willReturn(notFound()))
		and:
			response = transferClient.findById(transferId)
		then:
			response.isEmpty()
		and:
			noExceptionThrown()
	}
}
