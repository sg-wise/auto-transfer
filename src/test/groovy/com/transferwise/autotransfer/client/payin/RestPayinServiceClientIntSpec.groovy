package com.transferwise.autotransfer.client.payin

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.payin.interfaces.attempt.ResponseStatus
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static com.google.common.net.HttpHeaders.CONTENT_TYPE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestPayinServiceClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestPayinServiceClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/payin-service'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "makePayment calls correct endpoint to create payin attempt using Balance for transfer"() {
        given:
        def transferId = 123
        wireMockServer
                .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/transfers/${transferId}/attempts"))
                        .withRequestBody(equalToJson('{ "type": "BALANCE" }'))
                        .willReturn(created().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE)
                                .withBody('{ "type": "BALANCE", "status": "CREATED" }')
                        ))
        when:
            def response = client.makePayment(transferId)
        then:
            response.isPresent()
            response.get().status == ResponseStatus.CREATED
    }
}
