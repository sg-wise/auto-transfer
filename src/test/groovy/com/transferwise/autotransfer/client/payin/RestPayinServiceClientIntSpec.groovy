package com.transferwise.autotransfer.client.payin

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.MappingBuilder
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.payin.interfaces.attempt.ResponseStatus
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.reactive.function.client.WebClientResponseException

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static com.google.common.net.HttpHeaders.CONTENT_TYPE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestPayinServiceClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestPayinServiceClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/payin-service'
    private static final long TRANSFER_ID = 123L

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
            def response = client.makePayment(BalanceFundingRequest.builder()
                .transferId(transferId)
                .profileId(123L)
                .payinSessionId(UUID.randomUUID().toString())
                .build())
        then:
            response.isPresent()
            response.get().status == ResponseStatus.CREATED
    }

    def "getSenderName returns the first non-empty sender name on the transfer's newest completed payment"() {
        given:
            stubPayments(transferPayments().withQueryParam("includeSenderDetails", equalTo("true")), payments('''[
                {"state": "CAPTURED", "timeCreated": "2026-09-01T10:00:00Z", "senders": [{"senderName": "Older sender"}]},
                {"state": "FAILED", "timeCreated": "2026-09-03T10:00:00Z", "senders": [{"senderName": "Failed sender"}]},
                {"state": "AUTHORISED", "timeCreated": "2026-09-02T10:00:00Z",
                 "senders": [{"senderName": ""}, {"senderName": null}, {"senderName": "Rich guy"}]}
            ]'''))
        expect:
            client.getSenderName(TRANSFER_ID) == Optional.of("Rich guy")
    }

    def "getSenderName reads the sender name from a #state payment, which payin-service counts as completed"() {
        given:
            stubPayments(transferPayments(), payments("""[{"state": "${state}", "senders": [{"senderName": "Rich guy"}]}]"""))
        expect:
            client.getSenderName(TRANSFER_ID) == Optional.of("Rich guy")
        where:
            state << ["AUTHORISED", "CAPTURED", "CHARGED_BACK", "CHARGEBACK_REVERSED"]
    }

    def "getSenderName returns empty when payin-service has no completed payment with a sender name"() {
        given:
            stubPayments(transferPayments(), payments(body))
        expect:
            client.getSenderName(TRANSFER_ID) == Optional.empty()
        where:
            body << [
                    '[]',
                    '[{"state": "CAPTURED"}]',
                    '[{"state": "FAILED", "senders": [{"senderName": "Failed sender"}]}]',
                    '[{"state": "CAPTURED", "senders": [null]}]'
            ]
    }

    def "getSenderName fails with PayinClientException carrying the response error when payin-service fails"() {
        given:
            stubPayments(transferPayments(), response)
        when:
            client.getSenderName(TRANSFER_ID)
        then:
            def e = thrown(PayinClientException)
            responseError.isInstance(e.cause)
            e.isRejected() == rejected
        where:
            response             || responseError                                     | rejected
            forbidden()          || WebClientResponseException.Forbidden              | true
            serviceUnavailable() || WebClientResponseException.ServiceUnavailable     | false
    }

    private static MappingBuilder transferPayments() {
        return get(urlPathEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v3/payments/TRANSFER/${TRANSFER_ID}"))
    }

    private static ResponseDefinitionBuilder payments(String body) {
        return okForContentType(APPLICATION_JSON_VALUE, body)
    }

    private void stubPayments(MappingBuilder request, ResponseDefinitionBuilder response) {
        wireMockServer.stubFor(request.willReturn(response))
    }
}
