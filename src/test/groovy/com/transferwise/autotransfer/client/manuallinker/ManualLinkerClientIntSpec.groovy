package com.transferwise.autotransfer.client.manuallinker

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.wise.linkstate.interfaces.legacy.LegacyLinkType
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo
import static com.github.tomakehurst.wiremock.client.WireMock.get
import static com.github.tomakehurst.wiremock.client.WireMock.okJson
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo

class ManualLinkerClientIntSpec extends BaseIntegrationSpec {

	private static final String WIREMOCK_ENDPOINT_TEST_PREFIX = "/manual-linker"

	@Autowired
	private WireMockServer wireMockServer

	@Autowired
	private ManualLinkerClient manualLinkerClient

	def cleanup() {
		wireMockServer.resetAll()
	}

	def "check double approval for link works as expected"() {
		given:
            def responseJson = '''
                {
                    "message": null,
                    "object": {
                        "required": true,
                        "remark": "the remark",
                        "reason": "something"
                    },
                    "successful": true
                }
                '''
			wireMockServer.stubFor(
                get(urlPathEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/api/validate/doubleApproval"))
                    .withQueryParam('bankTransactionId', equalTo('11'))
                    .withQueryParam('linkableObjectId', equalTo('22'))
                    .withQueryParam('linkType', equalTo('RECEIVE'))
                    .withQueryParam('reviewerId', equalTo('1234'))
                    .withQueryParam('reviewerBackofficeId', equalTo('backofficeId_1234'))
                    .willReturn(okJson(responseJson))
            )
		when:
			def result = manualLinkerClient.checkDoubleApproval(
                11L,
                22L,
                LegacyLinkType.RECEIVE,
                1234L,
                'backofficeId_1234'
            ).block()
		then:
            result.isSuccessful()
			with(result.getObject()) {
				assert it.isRequired()
				assert it.getRemark() == "the remark"
				assert it.getReason() == "something"
			}
	}
}

