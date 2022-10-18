package com.transferwise.autotransfer.client.ninjas

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.get
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestNinjasClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestNinjasClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/ninjas'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "getUserTags calls correct endpoint and returns correct response"() {
        given:
            def userId = 123L
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/account/${userId}/tags"))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, '[{"dateCreated":"2018-08-28T16:30:58Z","actorId":8780657,"name":"email-verification-sent"},{"dateCreated":"2018-08-28T16:30:58Z","actorId":8780657,"name":"user-created-through-desktop"}]')))
        when:
            def response = client.getUserTags(userId)
        then:
            response.size() == 2
            response[0].name == "email-verification-sent"
            response[0].actorId == 8780657
            response[0].dateCreated
    }

    def "getSenderName calls correct endpoint and returns correct response"() {
        given:
            def transferId = 123L
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/transfers/${transferId}/sender-name"))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, '{"senderName": "Rich guy"}')))
        when:
            def response = client.getSenderName(transferId)
        then:
            response.get() == "Rich guy"
    }
}
