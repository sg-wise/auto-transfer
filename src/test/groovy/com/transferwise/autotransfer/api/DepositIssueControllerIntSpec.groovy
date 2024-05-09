package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import spock.lang.Shared
import spock.lang.Unroll

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.doThrow
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify
import static org.springframework.http.HttpStatus.FORBIDDEN
import static org.springframework.http.HttpStatus.OK

class DepositIssueControllerIntSpec extends BaseControllerSpec {

    @Shared
    def depositIssueEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()

    def "submitDepositIssue endpoint processes issue for actors with correct roles"() {
        given:
            doNothing().when(depositIssueTransferPipeline).process(any(), any(), anyLong(), anyLong())
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEvent)
                .headers(getBackofficeHeaders(Roles.ROLE_TRANSFER_DEPOSIT_ISSUE_EDIT))
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("Transfer created successfully")
            verify(depositIssueTransferPipeline, times(1)).process(any(), any(), anyLong(), anyLong())
    }

    def "submitDepositIssue endpoint processes issue for service actors with correct roles"() {
        given:
            doNothing().when(depositIssueTransferPipeline).process(any(), any(), anyLong(), any())
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEvent)
                .headers(spiffeAuthMocking.headersFor(Services.SELF_SERVICE).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("Transfer created successfully")
            verify(depositIssueTransferPipeline, times(1)).process(any(), any(), anyLong(), any())
    }

    def "submitDepositIssue endpoint does not process issue for user with incorrect role"() {
        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEvent)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTH_ASIA_DEV))
                .exchange()
                .expectStatus().isForbidden()
            verify(depositIssueTransferPipeline, never()).process(any(), any(), anyLong(), any())
    }

    def "submitDepositIssue endpoint includes error message"() {
        given:
            doThrow(new RuntimeException("Oh noes")).when(depositIssueTransferPipeline).process(any(), any(), anyLong(), anyLong())

        expect:
            webTestClient.post()
                .uri("/deposit-issues/").bodyValue(depositIssueEvent)
                .headers(getBackofficeHeaders(Roles.ROLE_TRANSFER_DEPOSIT_ISSUE_EDIT))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath('message').isEqualTo("Oh noes")
    }

    def "eligibility check on DepositIssue endpoint processes issue for actors with correct roles"() {
        given:
            doNothing().when(depositIssueTransferPipeline).eligibleBalanceRecipientForAutoTransfer(any())
        expect:
            webTestClient.post()
                    .uri("/deposit-issues/eligible").bodyValue(depositIssueEvent)
                    .headers(spiffeAuthMocking.headersFor(Services.SELF_SERVICE).rest())
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody(String.class).isEqualTo("Profile is eligible for auto transfer with balance")
    }

    def "eligibility check  endpoint includes error message"() {
        given:
            doThrow(new RuntimeException("no active balance for this profile and currency")).when(depositIssueTransferPipeline).eligibleBalanceRecipientForAutoTransfer(any())

        expect:
            webTestClient.post()
                    .uri("/deposit-issues/eligible").bodyValue(depositIssueEvent)
                    .headers(spiffeAuthMocking.headersFor(Services.LINKING).rest())
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody().jsonPath('message').isEqualTo("no active balance for this profile and currency")
    }

    @Unroll
    def "/deposit-issues/eligible auth works as expected"() {
        given:
            doNothing().when(depositIssueTransferPipeline).eligibleBalanceRecipientForAutoTransfer(any())
            def auth
            if (role) {
                auth = getBackofficeHeaders(role)
            } else if (spiffeService) {
                auth = spiffeAuthMocking.headersFor(spiffeService).rest()
            } else {
                auth = spiffeAuthMocking.headersFor(Services.LINKING).rest()
            }
        expect:
            webTestClient.post()
                    .uri("/deposit-issues/eligible").bodyValue(depositIssueEvent)
                    .headers(auth)
                    .exchange()
                    .expectStatus()
                    .isEqualTo(expectedStatusCode)
        where:
            role                  |     spiffeService           | expectedStatusCode
            "ROLE_BACS_OPS"       |     null                    | FORBIDDEN
            null                  |     Services.LINKING        | OK
            null                  |     Services.SELF_SERVICE   | OK
            null                  |     Services.ASIA_GATEWAY   | FORBIDDEN
    }
}
