package com.transferwise.autotransfer.client.transfer

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.web.client.RestTemplate

import static com.github.tomakehurst.wiremock.client.WireMock.get
import static com.github.tomakehurst.wiremock.client.WireMock.notFound
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestTransferClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	@Qualifier("transferRestTemplate")
	private RestTemplate restTemplate

	@Autowired
	private WireMockServer wireMockServer

	private TransferClient transferClient

	private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/transfer-service'

	def setup() {
		transferClient = new RestTransferClient(
				restTemplate,
		)
	}

	def cleanup() {
		wireMockServer.resetAll()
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
