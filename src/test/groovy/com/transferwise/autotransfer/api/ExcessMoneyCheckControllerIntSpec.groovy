package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.Permissions

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class ExcessMoneyCheckControllerIntSpec extends BaseControllerSpec {

    def "manual excess money check endpoint processes deposit event for actors with correct roles"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
        expect:
            webTestClient.post()
                .uri("/excess-money/manual/check/excessmoney").bodyValue(depositEvent)
                .headers(getBackofficeHeaders(Permissions.ROLE_TRANSFER_EXCESS_MONEY_VIEW))
                .exchange()
                .expectStatus().isOk()
            verify(excessMoneyCheckPipeline, times(1)).process(any(), any(), anyLong())
    }

    def "excess money transfer endpoint schedules transfer task for actors with correct roles"() {
        expect:
            webTestClient.post()
                .uri("/excess-money/transfer").bodyValue(new ExcessMoneyAccountModel(
                    userProfileId: 200L,
                    recipientId: 22L))
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
            verify(excessMoneyTransferService, times(1)).scheduleExcessMoneyTransferTask(any(), any())
    }
}
