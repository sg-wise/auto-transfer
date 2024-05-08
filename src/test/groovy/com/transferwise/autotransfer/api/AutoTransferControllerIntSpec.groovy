package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider

import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class AutoTransferControllerIntSpec extends BaseControllerSpec {

    def "resumeTransfer endpoint returns 200 when downstream service is allowed"() {
        given:
            def transferId = TestIdSequenceProvider.nextId
            doNothing().when(autoTransferService).addResumeTransferTask(transferId)
        expect:
            webTestClient.post()
                .uri("/v1/transfers/${transferId}/resume")
                .headers(spiffeAuthMocking.headersFor(Services.SELF_SERVICE).rest())
                .exchange()
                .expectStatus().isOk()
            verify(autoTransferService, times(1)).addResumeTransferTask(transferId)
    }

    def "resumeTransfer endpoint returns 403 when downstream service is not allowed"() {
        given:
            def transferId = TestIdSequenceProvider.nextId
        expect:
            webTestClient.post()
                .uri("/v1/transfers/${transferId}/resume")
                .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
                .exchange()
                .expectStatus().isForbidden()
    }
}
