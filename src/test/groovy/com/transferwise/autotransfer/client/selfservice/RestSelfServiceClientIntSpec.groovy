package com.transferwise.autotransfer.client.selfservice

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import static com.github.tomakehurst.wiremock.client.WireMock.*

class RestSelfServiceClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	private WireMockServer wireMockServer

	@Autowired
	private RestSelfServiceClient selfServiceClient

	private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/self-service'

	def cleanup() {
		wireMockServer.resetAll()
	}

	@Unroll
	def "openSelfServiceCase calls the correct self-service endpoint"() {
		given:
			def transferId = 1L
			def caseType = SelfServiceClient.Type.NAME_MISMATCH
			def payload = ["Hello":"World"]
		and:
			wireMockServer
					.stubFor(put(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/cases?transferId=${transferId}&type=${caseType.name()}"))
							.withRequestBody(equalToJson(jsonConverter.fromObject(payload)))
							.willReturn(ok()))
		when:
			selfServiceClient.openSelfServiceCase(transferId, caseType, payload)
		then:
			wireMockServer.verify(1, putRequestedFor(urlEqualTo("/self-service/cases?transferId=${transferId}&type=${caseType.name()}")))
			noExceptionThrown()
	}
}
