package com.transferwise.autotransfer.client.asiagateway

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.client.accountDetails.RestAccountDetailsClient
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Specification

import static com.github.tomakehurst.wiremock.client.WireMock.get
import static com.github.tomakehurst.wiremock.client.WireMock.notFound
import static com.github.tomakehurst.wiremock.client.WireMock.ok
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static com.google.common.net.HttpHeaders.CONTENT_TYPE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestAsiaGatewayClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestAsiaGatewayClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/asia-gateway'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "getDefaultAccount calls correct endpoint and returns correct response"() {
        given:
            def profileId = 123L
            def recipientId = 99L
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${profileId}/excess-money-account"))
                            .willReturn(ok().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE)
                                    .withBody("{ \"userProfileId\": ${profileId}, \"recipientId\": ${recipientId} }")))
        when:
            def response = client.getExcessMoneyAccount(profileId)
        then:
            response
            response.userProfileId == profileId
            response.recipientId == recipientId
    }

    def "getDefaultAccount returns null on 404 response"() {
        given:
            def profileId = 123L
            def recipientId = 99L
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${profileId}/excess-money-account"))
                            .willReturn(notFound()))
        when:
            def response = client.getExcessMoneyAccount(profileId)
        then:
            !response
            noExceptionThrown()
    }
}
