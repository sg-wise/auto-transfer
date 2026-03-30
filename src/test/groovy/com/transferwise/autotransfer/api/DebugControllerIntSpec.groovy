package com.transferwise.autotransfer.api

import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.fx.payment.SiteCurrency
import org.springframework.http.MediaType

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.doReturn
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
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTH_ASIA_DEV))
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
                .headers(getBackofficeHeaders(Roles.ROLE_TEAM_EAST_ASIA))
                .exchange()
                .expectStatus().isForbidden()
        testTasksService.getInterceptedNewTasks().size() == 0
    }

    def "open-missing-payment-request endpoint opens self service for user with correct role"() {
        when:
        webTestClient.post()
                .uri("/v1/debug/open-missing-payment-request?payoutTransferId=1&depositChannelReference=2")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTH_ASIA_DEV))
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
                .headers(getBackofficeHeaders(Roles.ROLE_TEAM_EAST_ASIA))
                .exchange()
                .expectStatus().isForbidden()
        then:
        verify(selfServiceClient, never()).openSelfServiceCase(any(), any(), any())
    }

    def "receive-only-account endpoint creates account for user with ROLE_SOUTHEAST_ASIA_DEV"() {
        given:
            def profileId = 1L
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).build()
            def request = TestFixtures.aReceiveOnlyAccountRequest("My Business", SiteCurrency.IDR, AccountDetailsType.IndonesianLocal)
            def account = TestFixtures.anAccount()
            account.currency = SiteCurrency.IDR.name()
            doReturn(account).when(accountDetailsClient).createAccount(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
        expect:
            webTestClient.post()
                    .uri("/v1/debug/receive-only-account/${profileId}")
                    .contentType(MediaType.APPLICATION_JSON).bodyValue(request)
                    .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                    .exchange()
                    .expectStatus().isOk()
    }
}
