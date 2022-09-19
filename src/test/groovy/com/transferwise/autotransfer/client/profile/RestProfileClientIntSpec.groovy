package com.transferwise.autotransfer.client.profile

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.profile.interfaces.ProfileType
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestProfileClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestProfileClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/profile-service'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "returns profile when it is found"() {
        given:
            wireMockServer.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/1"))
                    .willReturn(okForContentType(APPLICATION_JSON_VALUE, '{ "id": 1, "type": "PERSONAL", "address": { "addressFirstLine": "address 1st line"} }')))
        when:
            def result = client.getProfileById(1L)
        then:
            result
            result.id == 1
            result.type == ProfileType.PERSONAL
            result.address.addressFirstLine == "address 1st line"
    }
}
