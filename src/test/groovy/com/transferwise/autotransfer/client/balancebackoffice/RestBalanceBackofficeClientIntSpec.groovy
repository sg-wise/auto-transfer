package com.transferwise.autotransfer.client.balancebackoffice

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import org.springframework.beans.factory.annotation.Autowired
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
}
