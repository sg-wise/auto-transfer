package com.transferwise.autotransfer.client.manuallinker

import com.fasterxml.jackson.databind.ObjectMapper
import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.linking.api.dto.ApiResponse
import com.transferwise.linking.api.dto.manual.DoubleApprovalResponse
import com.wise.linkstate.interfaces.legacy.LegacyLinkType
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.get
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class ManualLinkerClientIntSpec extends BaseIntegrationSpec {
	private static final String WIREMOCK_ENDPOINT_TEST_PREFIX = "/manual-linker"

	@Autowired
	private WireMockServer wireMockServer

	@Autowired
	private ManualLinkerClient manualLinkerClient

	@Autowired
	private ObjectMapper objectMapper

	def cleanup() {
		wireMockServer.resetAll()
	}

	def "check double approval for link works as excpected"() {
		given:
			wireMockServer
					.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/api/validate/doubleApproval?bankTransactionId=11&linkableObjectId=22&linkType=RECEIVE&reviewerId=1234"))
							.willReturn(okForContentType(APPLICATION_JSON_VALUE, objectMapper.writeValueAsString(doubleApprovalResponse))))
		when:
			def result = manualLinkerClient.checkDoubleApproval(11L, 22L, LegacyLinkType.RECEIVE, 1234L).block()
		then:
            result.isSuccessful()
			with(result.getObject()) {
				assert it.isRequired()
				assert it.getRemark() == "the remark"
				assert it.getReason() == "something"
			}
	}

	private static ApiResponse<DoubleApprovalResponse> doubleApprovalResponse = new ApiResponse<>(
			DoubleApprovalResponse.builder()
					.required(true)
					.remark("the remark")
					.reason("something")
					.build());
}

