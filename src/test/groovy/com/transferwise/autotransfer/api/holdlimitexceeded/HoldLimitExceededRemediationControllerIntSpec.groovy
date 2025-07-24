package com.transferwise.autotransfer.api.holdlimitexceeded

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CreateTransferFromBalanceReservation
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.BalanceLimitActivationCommand
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommandDto
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod
import com.transferwise.autotransfer.model.holdlimitexceeded.InvalidExternalAccountDto
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import org.springframework.http.HttpStatusCode

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.when

class HoldLimitExceededRemediationControllerIntSpec extends BaseControllerSpec {

    private static final Long PROFILE_ID = 10L

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def "startRemediation endpoint processes StartHoldLimitRemediationCommand for actors with correct roles"() {
        given:
            def reservationTransactionId = 99L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            String reservationIdempotencyId = "abcd"
            def command = new StartHoldLimitRemediationCommand(PROFILE_ID, amount, currency, 5L, 88L, 77L, reservationIdempotencyId)
            when(balanceClient.createWithdrawal(eq(PROFILE_ID), any(), any())).thenReturn(BalanceTestFactory.aWithdrawalResponse(amount, currency, reservationTransactionId))
            when(asiaGatewayClient.getExcessMoneyAccount(eq(PROFILE_ID))).thenReturn(TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID))
            when(accountDetailsClient.getAccount(TestFixtures.TEST_RECIPIENT_ID)).thenReturn(AccountFactory.anAccount(PROFILE_ID, SiteCurrency.MYR))
            when(profileClient.getProfileById(PROFILE_ID)).thenReturn(ProfileFactory.aProfileWithProperties(profileId: PROFILE_ID, country: Country.MY))
        expect:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/start").bodyValue(command)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
    }

    def "completeRemediation endpoint processes CompleteHoldLimitRemediationDto for actors with correct roles"() {
        given:
            def recipientId = 5L
            LaunchpadTask launchpadTask1 = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(1L).build())
            def completeHoldLimitRemediationDto = new CompleteHoldLimitRemediationCommandDto(HoldLimitRemediationMethod.EXCESS_MONEY_ACCOUNT, launchpadTask1.getId(), recipientId, null)
            doReturn(TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID)).when(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID)
        expect:
            webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/complete").bodyValue(completeHoldLimitRemediationDto)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
    }

    def "getOpenLaunchpadTasksForProfile for actors with correct roles"() {
        given:
            LaunchpadTask launchpadTask1 = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(1L).build())
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/openedTasks")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$[0].id").isEqualTo(launchpadTask1.getId())
    }

    def "get task returns NO CONTENT 204 when launchpad task id doesn't exist"() {
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/context/tasks/100")
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isEqualTo(HttpStatusCode.valueOf(204))
    }

    def "get task returns FORBIDDEN 403 when querying for task owned by another profile id"() {
        given:
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID + 1).balanceReservationId(12L).build())
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/context/tasks/" + launchpadTask.id)
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isEqualTo(HttpStatusCode.valueOf(403))
    }

    def "get task returns 200 with correct task when querying for task owned by profile"() {
        given:
            MoneyValue deposit = new MoneyValue(BigDecimal.ONE, SiteCurrency.MYR)
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(12L).build())
            doReturn(ProfileFactory.aProfileWithProperties(country: Country.MY)).when(profileClient).getProfileById(PROFILE_ID)
            doReturn(BalanceTestFactory.aWithdrawalResponse(deposit.value, deposit.currency, 1000L)).when(balanceClient).getBalanceReservation(launchpadTask.balanceReservationId)
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/context/tasks/" + launchpadTask.id)
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath('launchpadTaskId').isEqualTo(launchpadTask.getId())
                .jsonPath('profileId').isEqualTo(PROFILE_ID)
                .jsonPath('$.reserved.value').isEqualTo(deposit.value.toString())
                .jsonPath('$.reserved.currency').isEqualTo(deposit.currency.alpha3Code)
                .jsonPath('$.limit.value').isEqualTo(20000)
                .jsonPath('$.limit.currency').isEqualTo(SiteCurrency.MYR.alpha3Code)
    }

    def "manualTransferFromBalanceReservation returns 200"() {
        given:
            def recipientId = 5L
            def balanceReservationId = 12L
        expect:
            def interceptedTaskId = null
            testTasksService.interceptNewTasks { task ->
                assert task.getType() == TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name()
                interceptedTaskId = task.getTaskId().toString()
                task.getData() == jsonConverter.fromObjectToBytes(new TransferFromBalanceReservationCommand(PROFILE_ID, recipientId, balanceReservationId))
                true // Return true to match the task
            }

            def response  = webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/manual/transfer-from-balance-reservation?recipientId=5&balanceReservationId=12")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
                .expectBody(String)
                .returnResult()

        assert response.responseBody == interceptedTaskId
    }

    def "manualTransferFromBalanceReservation returns 403 when unauthorised"() {
        expect:
            def response  = webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/manual/transfer-from-balance-reservation?recipientId=5&balanceReservationId=12")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTH_ASIA_DEV))
                .exchange()
                .expectStatus().isForbidden()
    }

    def "deleteInvalidExternalAccount endpoint processes invalidExternalAccountDto for actors with correct roles"() {
        given:
            def userId = 99L
            def currency = SiteCurrency.USD
            def command = new InvalidExternalAccountDto(userId, currency)
            when(asiaGatewayClient.getExcessMoneyAccount(eq(PROFILE_ID))).thenReturn(TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID))
            doNothing().when(asiaGatewayClient).deleteExcessMoneyAccount(eq(PROFILE_ID))
            doNothing().when(notificationServiceClient).sendNotification(any())
        expect:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/invalid-external-account/delete").bodyValue(command)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
    }

    def "deleteInvalidExternalAccount endpoint returns 404 when no EA present for profileId"() {
        given:
            def userId = 99L
            def currency = SiteCurrency.USD
            def command = new InvalidExternalAccountDto(userId, currency)
            when(asiaGatewayClient.getExcessMoneyAccount(eq(PROFILE_ID))).thenReturn(null)
        expect:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/invalid-external-account/delete").bodyValue(command)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isNotFound()
    }
}
