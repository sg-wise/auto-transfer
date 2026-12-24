package com.transferwise.autotransfer.client.balancebackoffice

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.reactive.function.client.WebClientResponseException
import spock.lang.Unroll
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse
import static com.github.tomakehurst.wiremock.client.WireMock.delete
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.post
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestBalanceBackofficeClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestBalanceBackofficeClient balanceBackofficeClient

    private static final String WIREMOCK_ENDPOINT_TEST_PREFIX = "/balance-backoffice"

    def setup() {
        wireMockServer.resetAll()
    }

    def "createReservation works"() {
        given:
            def profileId = 123L
            def uuid = UUID.randomUUID()
            def amount = new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD)
            def createReservationRequest = ReservationRequest.builder()
                .allowedSources(List.of(SiteCurrency.USD))
                .amount(amount)
                .ignoreConversionFee(true)
                .reason("HOLD_LIMIT_REMEDIATION")
                .build()
            def expectedResponse = ReservationResponse.builder()
                .balanceTransactionId(111L)
                .amount(amount)
                .reason("HOLD_LIMIT_REMEDIATION")
                .build()
        and:
            wireMockServer.stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${profileId}/reservations"))
                .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
        when:
            def response = balanceBackofficeClient.createReservation(profileId, createReservationRequest, uuid)
        then:
            noExceptionThrown()
            expectedResponse == response
    }

    def "createReservation throws when no payload given"() {
        given:
            def profileId = 123L
            def uuid = UUID.randomUUID()
        when:
            balanceBackofficeClient.createReservation(profileId, null, uuid)
        then:
            thrown(IllegalArgumentException)
    }

    def "releaseReservation propagates completed withdrawal error"() {
        given:
            wireMockServer.stubFor(delete(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/123/reservations/456"))
                .willReturn(aResponse().withStatus(422).withHeader("Content-Type", APPLICATION_JSON_VALUE)
                    .withBody('{"code":"wrong.transaction.state","message":"Cannot cancel withdrawal 456 in COMPLETED state"}')))
        when:
            balanceBackofficeClient.releaseReservation(123L, 456L)
        then:
            def exception = thrown(WebClientResponseException)
            exception.statusCode.value() == 422
    }

    def "releaseReservation returns RELEASED on a successful release"() {
        given:
            wireMockServer.stubFor(delete(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/123/reservations/456"))
                .willReturn(aResponse().withStatus(204)))
        expect:
            balanceBackofficeClient.releaseReservation(123L, 456L) == ReservationReleaseStatus.RELEASED
    }

    @Unroll
    def "releaseReservation propagates unrelated response: #description"() {
        given:
            wireMockServer.stubFor(delete(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/123/reservations/456"))
                .willReturn(aResponse().withStatus(status).withHeader("Content-Type", APPLICATION_JSON_VALUE).withBody(body)))
        when:
            balanceBackofficeClient.releaseReservation(123L, 456L)
        then:
            def exception = thrown(WebClientResponseException)
            exception.statusCode.value() == status
        where:
            description        | status | body
            "different status" | 500    | '{"code":"wrong.transaction.state","message":"COMPLETED"}'
            "different code"   | 422    | '{"code":"other.error","message":"COMPLETED"}'
            "different state"  | 422    | '{"code":"wrong.transaction.state","message":"PENDING"}'
            "different id"     | 422    | '{"code":"wrong.transaction.state","message":"Cannot cancel withdrawal 789 in COMPLETED state"}'
            "extra text"       | 422    | '{"code":"wrong.transaction.state","message":"Cannot cancel withdrawal 456 in COMPLETED state extra"}'
            "missing message"  | 422    | '{"code":"wrong.transaction.state"}'
            "invalid JSON"     | 422    | 'not json'
    }
}
