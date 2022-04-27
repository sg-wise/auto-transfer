package com.transferwise.autotransfer.client.selfservice

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.web.client.RestTemplate
import spock.lang.Unroll

import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson
import static com.github.tomakehurst.wiremock.client.WireMock.ok
import static com.github.tomakehurst.wiremock.client.WireMock.put
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo

class RestSelfServiceClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	@Qualifier("selfServiceRestTemplate")
	private RestTemplate selfServiceRestTemplate

	@Autowired
	private WireMockServer wireMockServer

	private SelfServiceClient selfServiceClient

	private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/self-service'

	def setup() {
		selfServiceClient = new RestSelfServiceClient(
				selfServiceRestTemplate,
		)
	}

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
			noExceptionThrown()
	}
}
