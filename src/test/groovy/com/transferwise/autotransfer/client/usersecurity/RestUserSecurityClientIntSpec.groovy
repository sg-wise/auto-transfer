package com.transferwise.autotransfer.client.usersecurity

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.security.v1.cmd.CreateDeactivationCommand
import com.transferwise.security.v1.model.DeactivationReason
import com.transferwise.security.v1.response.DeactivationValue
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static com.google.common.net.HttpHeaders.CONTENT_TYPE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestUserSecurityClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestUserSecurityClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/user-security'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "create calls correct endpoint and returns correct response"() {
        given:
            def userId = 123L
            def reason = DeactivationReason.DUPLICATE_ACCOUNT_OPS
            def request = new CreateDeactivationCommand(reason.toString())
            def response = DeactivationValue.builder().id(99L).active(true).reason(reason.toString()).build()
        and:
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/users/${userId}/deactivations"))
                            .withRequestBody(equalToJson(jsonConverter.fromObject(request)))
                            .willReturn(ok().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE).withBody(jsonConverter.fromObject(response))))
        when:
            def result = client.addDeactivation(userId, reason)
        then:
            result
            result.id == result.id
            result.active
            result.reason == response.reason
            noExceptionThrown()
    }
}
