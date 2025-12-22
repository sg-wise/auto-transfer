package com.transferwise.autotransfer.client.approvedSender

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.client.approvedsender.WebApprovedSenderClient
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor
import com.transferwise.common.servicecomms.ServiceCallManager
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.web.reactive.function.client.WebClient

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo
import static com.github.tomakehurst.wiremock.client.WireMock.okJson
import static com.github.tomakehurst.wiremock.client.WireMock.post
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo

class WebApprovedSenderClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	@Qualifier("webApprovedSenderClient")
	private WebClient approvedSenderClient

	@Autowired
	private ServiceCallManager serviceCallManager

	@Autowired
	private WireMockServer wireMockServer

	private WebApprovedSenderClient webApprovedSenderClient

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
            def reviewer = new Actor.BackofficeActor('BO_123')
		and:
			wireMockServer.stubFor(
                post(urlPathEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + '/v1/linking/save'))
                        .withQueryParam('transactionId', equalTo(transactionId.toString()))
                        .withQueryParam('transferId', equalTo(transferId.toString()))
                        .withQueryParam('reviewerBoId', equalTo(reviewer.backofficeId()))
                        // Approved sender accounts returns content type "application/json" but sends a plain text boolean
                        .willReturn(okJson("true"))
            )
		when:
			def result = webApprovedSenderClient.saveApprovedSender(transactionId, transferId, reviewer)
		then:
			result == true
	}
}

