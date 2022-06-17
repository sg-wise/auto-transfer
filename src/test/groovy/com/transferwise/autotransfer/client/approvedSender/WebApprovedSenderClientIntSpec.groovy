package com.transferwise.autotransfer.client.approvedSender

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.client.approvedsender.WebApprovedSenderClient
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.common.mapper.DefaultJsonConverter
import com.transferwise.common.mapper.JsonConverter
import com.transferwise.common.servicecomms.ServiceCallManager
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.web.reactive.function.client.WebClient

import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.post
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class WebApprovedSenderClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	@Qualifier("webApprovedSenderClient")
	private WebClient approvedSenderClient

	@Autowired
	private ServiceCallManager serviceCallManager

	@Autowired
	private WireMockServer wireMockServer

	private WebApprovedSenderClient webApprovedSenderClient

	private static final JsonConverter jsonConverter = new DefaultJsonConverter()

	private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/approved-sender-accounts'

	def setup() {
		webApprovedSenderClient = new WebApprovedSenderClient(approvedSenderClient, serviceCallManager)
	}

	def cleanup() {
		wireMockServer.resetAll()
	}

	def "saveApprovedSender calls the correct endpoint to save approved sender account"() {
		given:
			def transactionId = 1L
			def transferId = 11L
			def reviewerId = 1234L
		and:
			wireMockServer
					.stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/linking/save?transactionId=${transactionId}&transferId=${transferId}&reviewerId=${reviewerId}"))
							.willReturn(okForContentType(APPLICATION_JSON_VALUE, "true")))
		when:
			def result = webApprovedSenderClient.saveApprovedSender(transactionId, transferId, reviewerId)
		then:
			result == true
	}
}

