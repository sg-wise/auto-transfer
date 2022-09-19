package com.transferwise.autotransfer.client.identity

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestIdentityClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestIdentityClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/identity-service'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "getUserByEmail calls correct endpoint and returns correct response"() {
        given:
            def email = "ops1@tw.ee"
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/api/v1/users/search"))
                            .withRequestBody(equalToJson("{ \"email\": \"${email}\" }"))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, "{ \"userId\": 123, \"email\": \"${email}\" }")))
        when:
            def response = client.getUserByEmail(email)
        then:
            response.isPresent()
            response.get().userId == 123L
            response.get().email == email
    }

    def "getUserByEmail returns empty optional for 404"() {
        given:
        def email = "ops1@tw.ee"
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/api/v1/users/search"))
                            .withRequestBody(equalToJson("{ \"email\": \"${email}\" }"))
                            .willReturn(notFound()))
        when:
            def response = client.getUserByEmail(email)
        then:
            response.isEmpty()
            noExceptionThrown()
    }
}
