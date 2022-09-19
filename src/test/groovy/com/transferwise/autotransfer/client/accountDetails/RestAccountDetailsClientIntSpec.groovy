package com.transferwise.autotransfer.client.accountDetails

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.account.interfaces.ErrorResponse
import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.Name
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.fx.payment.SiteCurrency
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static com.google.common.net.HttpHeaders.CONTENT_TYPE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestAccountDetailsClientIntSpec extends BaseIntegrationSpec {


    @Autowired
    private RestAccountDetailsClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/account-details'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "getAccount calls correct endpoint and returns correct response"() {
        given:
            def accountId = 1L
            def account = anAccount(accountId)
            def jsonResponse = jsonConverter.fromObject(account)
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/accounts/${accountId}"))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonResponse)))
        when:
            def response = client.getAccount(accountId)
        then:
            response == account
    }

    def "getAccount for 404 response"() {
        given:
            def accountId = 1L
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/accounts/${accountId}"))
                            .willReturn(notFound()))
        when:
            def response = client.getAccount(accountId)
        then:
            !response
    }

    def "create calls correct endpoint and returns correct response"() {
        given:
            def createRequest = aAccount()
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/accounts"))
                            .withRequestBody(equalToJson(jsonConverter.fromObject(createRequest)))
                            .willReturn(created().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE).withBody(jsonConverter.fromObject(anAccount(1L)))))
        when:
            def response = client.createAccount(createRequest)
        then:
            response.getId() == 1L
    }

    def "create throws illegal argument exception with error message if creation fails"() {
        given:
            def createRequest = aAccount()
            def errorResponse = anErrorResponse()
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/accounts"))
                            .withRequestBody(equalToJson(jsonConverter.fromObject(createRequest)))
                            .willReturn(badRequestEntity().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE).withBody(jsonConverter.fromObject(errorResponse))))
        when:
            client.createAccount(createRequest)
        then:
            def ex = thrown(IllegalArgumentException)
            ex.message == "some.error.code"
    }

    def "getDefaultAccount calls correct endpoint and returns correct response"() {
        given:
            def request = aDefaultAccountRequest()
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/default-accounts/accounts?userId=1&currency=INR"))
                            .willReturn(ok().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE).withBody(jsonConverter.fromObject(anAccount(1L)))))
        when:
            def response = client.getDefaultAccount(request)
        then:
            response.get().getId() == 1L
    }

    def "getDefaultAccount returns null when account is not found"() {
        given:
        def request = aDefaultAccountRequest()
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/default-accounts/accounts?userId=1&currency=INR"))
                            .willReturn(notFound()))
        when:
            def response = client.getDefaultAccount(request)
        then:
            !response
    }

    private static anErrorResponse() {
        def response = new ErrorResponse()
        def error = new ErrorResponse.Error()
        error.setMessage("something went bad")
        error.setCode("some.error.code")
        response.errors = [error]
        return response
    }

    private static aDefaultAccountRequest() {
        AccountDetailsClient.DefaultAccountRequest.builder().userId(1L).currency(SiteCurrency.INR).build()
    }

    private static aAccount() {
        new Account([
                creatorId: 1L,
                profileId: 2L,
                name: new Name([fullName: "flying lotus"]),
                currency: "INR",
                type: "IndianLocal",
                legalEntityType: "PERSON",
                ownedByCustomer: true,
                details: [accountNumber: "1111111111", ifscCode: "HDFC0000001"]
        ])
    }

    private static anAccount(id) {
        new Account(
                id: id
        )
    }
}
