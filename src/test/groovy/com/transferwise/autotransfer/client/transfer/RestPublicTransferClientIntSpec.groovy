package com.transferwise.autotransfer.client.transfer

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.client.ClientException
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.publictransfer.api.TransferAttribute
import com.transferwise.publictransfer.api.TransferCreationCommand
import com.transferwise.publictransfer.api.TransferMetadata
import com.transferwise.transfer.api.entity.TransferAttributeDto
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.reactive.function.client.WebClientResponseException

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.INITIATION_FLOW
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.BALANCE_DEPOSIT
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestPublicTransferClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private WireMockServer wireMockServer

    @Autowired
    private RestPublicPublicTransferClient transferClient

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/public-transfer-service'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "createTransfer calls the correct endpoint with the correct payload"() {
        given:
            def transferCreationCommand = aTransferCreationCommand()
            def idempotenceId = UUID.randomUUID()
            def response = aPublicTransferDto()
        and:
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/internal/v2/transfers/"))
                            .withRequestBody(equalToJson(jsonConverter.fromObject(transferCreationCommand)))
                            .withHeader("X-idempotence-uuid", equalTo(idempotenceId.toString()))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(response))))
        when:
            def result = transferClient.createTransfer(transferCreationCommand, idempotenceId)
        then:
            result
            result == response
    }

    def "createTransfer throws wrapped exception upon error"() {
        given:
            def transferCreationCommand = aTransferCreationCommand()
            def idempotenceId = UUID.randomUUID()
        and:
            wireMockServer
                .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/internal/v2/transfers/"))
                    .withRequestBody(equalToJson(jsonConverter.fromObject(transferCreationCommand)))
                    .withHeader("X-idempotence-uuid", equalTo(idempotenceId.toString()))
                    .willReturn(serverError()))
        when:
            transferClient.createTransfer(transferCreationCommand, idempotenceId)
        then:
            def ex = thrown(ClientException)
            ex.getCause() instanceof WebClientResponseException.InternalServerError
            ex.isTransient()
    }

    def "createTransferAttribute calls the correct endpoint with the correct payload"() {
        given:
            def transferId = 999L
            def request = aTransferAttributeDto(transferId)
            def response = request
        and:
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/transfers/${transferId}/attributes"))
                            .withRequestBody(equalToJson(jsonConverter.fromObject(request)))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(response))))
        when:
            def result = transferClient.createTransferAttribute(
                    request.transferId,
                    INITIATION_FLOW,
                    BALANCE_DEPOSIT)
        then:
            result
            result == response
    }

    def static aPublicTransferDto() {
        new PublicTransferDto(id: 999L)
    }

    def static aTransferAttributeDto(long transferId) {
        TransferAttributeDto.builder()
                .transferId(transferId)
                .type(INITIATION_FLOW.name())
                .value(BALANCE_DEPOSIT.name())
                .active(true)
                .build();
    }

    def static aTransferCreationCommand() {
        def transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference("payment-reference");
        transferCreationCommand.setRecipientId(1L)
        transferCreationCommand.setTransferMetadata(
                new TransferMetadata(transferPurposes: "TRANSFER_PURPOSE_CODE")
        )
        transferCreationCommand.setQuoteUuid("quote-uuid")
        transferCreationCommand.setUserId(2L)
        transferCreationCommand.setTransferAttributes(
                [new TransferAttribute(INITIATION_FLOW.name(), BALANCE_DEPOSIT.name())]
        )
        return transferCreationCommand
    }
}
