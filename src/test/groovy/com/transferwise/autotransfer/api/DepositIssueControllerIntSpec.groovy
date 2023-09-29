package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.Permissions
import spock.lang.Shared

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class DepositIssueControllerIntSpec extends BaseControllerSpec {

    @Shared
    def depositIssueEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()

    def "submitDepositIssue endpoint processes issue for actors with correct roles"() {
        given:
            doNothing().when(depositIssueTransferPipeline).process(any(), any(), anyLong())
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEvent)
                .headers(getBackofficeHeaders(Permissions.ROLE_TRANSFER_DEPOSIT_ISSUE_EDIT))
                .exchange()
                .expectStatus().isOk()
            verify(depositIssueTransferPipeline, times(1)).process(any(), any(), anyLong())
    }

    def "submitDepositIssue endpoint processes issue for service actors with correct roles"() {
        given:
            doNothing().when(depositIssueTransferPipeline).process(any(), any(), anyLong())
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEvent)
                .headers(legacyCompatibilityMocking.bouncerServiceHeadersFor("self-service", [Permissions.ROLE_SPIFFE_SELF_SERVICE]).rest())
                .exchange()
                .expectStatus().isOk()
            verify(depositIssueTransferPipeline, times(1)).process(any(), any(), anyLong())
    }

    def "submitDepositIssue endpoint does not process issue for user with correct role"() {
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEvent)
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTH_ASIA_DEV))
                .exchange()
                .expectStatus().isForbidden()
            verify(depositIssueTransferPipeline, never()).process(any(), any(), anyLong())
    }
}
