package com.transferwise.autotransfer.client.deactivation

import com.fasterxml.jackson.databind.ObjectMapper
import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.client.deactivation.model.DeactivationState
import com.transferwise.autotransfer.client.deactivation.model.DeactivationUserState
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.get
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestDeactivationClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	private RestDeactivationClient client

	@Autowired
	private WireMockServer wireMockServer

	private ObjectMapper mapper = new ObjectMapper()

	private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/deactivation'

	def cleanup() {
		wireMockServer.resetAll()
	}

	def "deactivation client calls correct endpoint and returns value"() {
		given:
			def userId = 12345L
			def userState = DeactivationUserState.builder()
				.userId(userId)
				.state(DeactivationState.DEACTIVATED)
				.build()
			wireMockServer.stubFor(
				get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/deactivation/user/${userId}/state"))
					.willReturn(okForContentType(APPLICATION_JSON_VALUE, mapper.writeValueAsString(userState)))
			)
		when:
			var response = client.getUserState(userId)
		then:
			response != null
			response.userId == userState.userId
			response.state == userState.state
	}

}
