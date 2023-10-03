package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class ExcessMoneyCheckControllerIntSpec extends BaseControllerSpec {

    def "manual excess money check endpoint processes deposit event for actors with correct roles"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            doReturn(TestFixtures.aPersonalProfile()).when(profileClient).getProfileById(eq(depositEvent.getProfileId()))
        expect:
            webTestClient.post()
                .uri("/excess-money/manual/check/excessmoney").bodyValue(depositEvent)
                .headers(getBackofficeHeaders(Roles.ROLE_TRANSFER_EXCESS_MONEY_VIEW))
                .exchange()
                .expectStatus().isOk()
            verify(excessMoneyCheckPipeline, times(1)).process(any(), any(), anyLong(), anyLong())
    }

    def "excess money transfer endpoint schedules transfer task for actors with correct roles"() {
        expect:
            webTestClient.post()
                .uri("/excess-money/transfer").bodyValue(new ExcessMoneyAccountModel(
                    userProfileId: 200L,
                    recipientId: 22L))
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
            verify(excessMoneyTransferService, times(1)).scheduleExcessMoneyTransferTask(any(), any())
    }

    def "excess money transfer endpoint schedules transfer task for incoming request from authorised service"() {
        expect:
            webTestClient.post()
                .uri("/excess-money/transfer").bodyValue(new ExcessMoneyAccountModel(
                userProfileId: 200L,
                recipientId: 22L))
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isOk()
            verify(excessMoneyTransferService, times(1)).scheduleExcessMoneyTransferTask(any(), any())
    }

    def "excess money transfer endpoint does not schedule transfer task for incoming request from un-authorised service"() {
        expect:
            webTestClient.post()
                .uri("/excess-money/transfer").bodyValue(new ExcessMoneyAccountModel(
                userProfileId: 200L,
                recipientId: 22L))
                .headers(spiffeAuthMocking.headersFor(Services.SELF_SERVICE).rest())
                .exchange()
                .expectStatus().isForbidden()
            verify(excessMoneyTransferService, never()).scheduleExcessMoneyTransferTask(any(), any())
    }
}
