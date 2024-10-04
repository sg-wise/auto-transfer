package com.transferwise.autotransfer.client.profile

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.profile.interfaces.AssociatedUser
import com.transferwise.profile.interfaces.ProfileType
import java.time.LocalDateTime
import org.springframework.beans.factory.annotation.Autowired
import static com.github.tomakehurst.wiremock.client.WireMock.get
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestProfileClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestProfileClient client

    @Autowired
    private WireMockServer wireMockServer

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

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

    def "returns associated profiles"() {
        given:
            def mockResponse = List.of(new AssociatedUser.AssociatedUserBuilder().id(2).email("dummyemail@wise.com").dateCreated(LocalDateTime.now()).build())
            wireMockServer.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/1/associated-users"))
                .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(mockResponse))))
        when:
            def result = client.getAssociatedUsers(1L)
        then:
            result.size() == 1
            result.get(0).id == 2
            result.get(0).email == "dummyemail@wise.com"
    }
}
