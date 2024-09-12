package com.transferwise.autotransfer.client.verification

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.fx.verification.interfaces.model.VerifiableTransferDTO
import com.transferwise.fx.verification.interfaces.model.transferpurpose.TransferPurposeDTO
import com.transferwise.fx.verification.interfaces.model.transferpurposev2.SaveTransferPurposeCommand
import com.transferwise.fx.verification.interfaces.model.transferpurposev2.SaveTransferPurposeResult
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static com.google.common.net.HttpHeaders.CONTENT_TYPE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class InternalVerificationClientIntSpec extends BaseIntegrationSpec {
    @Autowired
    private InternalRestVerificationClient verificationClient

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/verification-service'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "updates the transfer purpose on transfer correctly"() {
        given:
            def saveTransferPurposeCommand = saveTransferPurposeCommand()
            def response = SaveTransferPurposeResult.builder()
                    .successful(true)
                    .build()
        and:
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/api/v2/profile/1/requirements/transfer-purpose"))
                            .withRequestBody(equalToJson(jsonConverter.fromObject(saveTransferPurposeCommand)))
                            .willReturn(ok().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE).withBody(jsonConverter.fromObject(response))))
        when:
            def result = verificationClient.updateTransferPurpose(saveTransferPurposeCommand).block()
        then:
            result
            result.isSuccessful()
    }

    def "getCredentialState calls correct endpoint and returns valid response"() {
        given:
            def profileId = 111L
            def credentialType = "business"
            def jsonResponse = """
            {
              "state": "VERIFIED"
            }
            """.trim()
            wireMockServer
                .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/api/v2/profiles/${profileId}/credentials/${credentialType}/state"))
                    .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonResponse)))
        when:
            def response = verificationClient.getCredentialState(profileId, credentialType).block()
        then:
            response
            with(response) {
                it.state == "VERIFIED"
            }
    }

    static def saveTransferPurposeCommand() {
        def transfer = VerifiableTransferDTO.builder()
                .transferId(1L)
                .profileId(1L)
                .build()
        def transferPurpose = new TransferPurposeDTO()
        transferPurpose.setCode("P0802")
        transferPurpose.setRationale("RECEIVE_INR_BUSINESS")
        SaveTransferPurposeCommand.builder().transfer(transfer).transferPurposes(List.of(transferPurpose)).build()
    }
}
