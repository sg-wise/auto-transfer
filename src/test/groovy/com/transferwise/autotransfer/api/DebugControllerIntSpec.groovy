package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.Permissions
import com.transferwise.autotransfer.tasks.TaskType
import org.springframework.http.MediaType

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class DebugControllerIntSpec extends BaseControllerSpec {

    def "auto-transfer-receive-only-deposit-event endpoint kicks off task for user with correct role"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            testTasksService.interceptNewTasks { it -> it.getType() == TaskType.RECEIVE_ONLY_DEPOSIT.name() }
        expect:
            webTestClient.post()
                .uri("/v1/debug/auto-transfer-receive-only-deposit-event").bodyValue(depositEvent)
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTH_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
            testTasksService.getInterceptedNewTasks().size() == 1
    }

    def "auto-transfer-receive-only-deposit-event endpoint does not kick off task for user with incorrect role"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            testTasksService.interceptNewTasks { it -> it.getType() == TaskType.RECEIVE_ONLY_DEPOSIT.name() }
        expect:
            webTestClient.post()
                .uri("/v1/debug/auto-transfer-receive-only-deposit-event").bodyValue(depositEvent)
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isForbidden()
            testTasksService.getInterceptedNewTasks().size() == 0
    }

    def "open-missing-payment-request endpoint opens self service for user with correct role"() {
        when:
            webTestClient.post()
                .uri("/v1/debug/open-missing-payment-request?payoutTransferId=1&depositChannelReference=2")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTH_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
        then:
            verify(selfServiceClient, times(1)).openSelfServiceCase(any(), any(), any())
    }

    def "open-missing-payment-request endpoint does not kick off task for user with incorrect role"() {
        when:
            webTestClient.post()
                .uri("/v1/debug/open-missing-payment-request?payoutTransferId=1&depositChannelReference=2")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isForbidden()
        then:
            verify(selfServiceClient, never()).openSelfServiceCase(any(), any(), any())
    }
}
