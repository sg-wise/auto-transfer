package com.transferwise.autotransfer.api.holdlimitexceeded


import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommandDto
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.InvalidExternalAccountDto
import com.transferwise.autotransfer.model.holdlimitexceeded.ManualHoldLimitRemediationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import org.awaitility.core.ConditionTimeoutException
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode

import java.time.Instant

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
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/start").body(command)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
    }

    def "completeRemediation endpoint processes CompleteHoldLimitRemediationDto for actors with correct roles"() {
        given:
            def recipientId = 5
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(PROFILE_ID).balanceReservationId(1L).build())
            def completeHoldLimitRemediationDto = new CompleteHoldLimitRemediationCommandDto(HoldLimitRemediationMethod.EXCESS_MONEY_ACCOUNT, holdLimitBreach.getId(), recipientId, null)
            doReturn(TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID)).when(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID)
        expect:
            webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/complete").body(completeHoldLimitRemediationDto)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
    }

    def "getOpenHoldLimitBreachForProfile for actors with correct roles"() {
        given:
            HoldLimitBreach HoldLimitBreach1 = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(PROFILE_ID).balanceReservationId(1L).build())
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/openedTasks")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$[0].id").isEqualTo(HoldLimitBreach1.getId())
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
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(PROFILE_ID + 1).balanceReservationId(12L).build())
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/context/tasks/" + holdLimitBreach.id)
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isEqualTo(HttpStatusCode.valueOf(403))
    }

    def "get task returns 200 with correct task when querying for task owned by profile"() {
        given:
            MoneyValue deposit = new MoneyValue(BigDecimal.ONE, SiteCurrency.MYR)
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(PROFILE_ID).balanceReservationId(12L).build())
            doReturn(ProfileFactory.aProfileWithProperties(country: Country.MY)).when(profileClient).getProfileById(PROFILE_ID)
            doReturn(BalanceTestFactory.aWithdrawalResponse(deposit.value, deposit.currency, 1000L)).when(balanceClient).getBalanceReservation(holdLimitBreach.getBalanceReservationId())
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/context/tasks/" + holdLimitBreach.getId())
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath('launchpadTaskId').isEqualTo(holdLimitBreach.getId())
                .jsonPath('profileId').isEqualTo(PROFILE_ID)
                .jsonPath('$.reserved.value').isEqualTo(deposit.value.toString())
                .jsonPath('$.reserved.currency').isEqualTo(deposit.currency.alpha3Code)
                .jsonPath('$.limit.value').isEqualTo(20000)
                .jsonPath('$.limit.currency').isEqualTo(SiteCurrency.MYR.alpha3Code)
    }

    def "manualHoldLimitRemediationComplete returns 200"() {
        given:
            def recipientId = 5L
            def balanceReservationId = 12L
            def command = new ManualHoldLimitRemediationCommand(PROFILE_ID, recipientId, balanceReservationId)
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(PROFILE_ID).balanceReservationId(balanceReservationId).build())
        expect:
            webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/manual/complete")
                .body(command)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
    }

    def "manualHoldLimitRemediationComplete returns 403 when unauthorised"() {
        given:
            def recipientId = 5L
            def balanceReservationId = 12L
            def command = new ManualHoldLimitRemediationCommand(PROFILE_ID, recipientId, balanceReservationId)
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(PROFILE_ID).balanceReservationId(balanceReservationId).build())
        expect:
            webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/hold-limit-remediation/manual/complete")
                .body(command)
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
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/invalid-external-account/delete").body(command)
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
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/invalid-external-account/delete").body(command)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isNotFound()
    }

    def "closeHoldLimitBreach endpoint returns 200"() {
        given:
            def holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(PROFILE_ID).balanceReservationId(99L).build())
            doReturn(ProfileFactory.aProfileWithProperties(id: PROFILE_ID)).when(profileClient).getProfileById(PROFILE_ID)
        expect:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/launchpadTask/${holdLimitBreach.getId()}/close")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()

            holdLimitBreachRepository.findHoldLimitBreachById(holdLimitBreach.getId()).closingReason == HoldLimitBreachClosingReason.MANUALLY_CLOSED
    }

    def "closeHoldLimitBreach endpoint returns 404 when task not found"() {
        expect:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/launchpadTask/99999/close")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isNotFound()
                .expectBody(String)
                .isEqualTo("Invalid request for launchpadTask 99999")
    }

    def "closeHoldLimitBreach endpoint returns 400 when task does not belong to profile"() {
        given:
            def otherProfileId = PROFILE_ID + 1
            def holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(otherProfileId).balanceReservationId(99L).build())
        expect:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/launchpadTask/${holdLimitBreach.getId()}/close")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isBadRequest()
    }

    def "closeHoldLimitBreach endpoint returns 400 when task is already closed"() {
        given:
            def holdLimitBreach = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(99L)
                    .closedAt(Instant.now())
                    .build()
            )
        expect:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/launchpadTask/${holdLimitBreach.getId()}/close")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isBadRequest()
    }

    def "releaseReservationsBelowHoldLimit schedules a BELOW_HOLD_LIMIT release task for the profile"() {
        given:
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(PROFILE_ID).balanceReservationId(77L).build())
        when:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/release-below-limit")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isAccepted()
        then:
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name(), null, 1)
            tasks.size() == 1
            tasks[0].getData() == jsonConverter.fromObjectToBytes(new HoldLimitReservationReleaseCommand(PROFILE_ID, HoldLimitReservationReleaseCommand.ReleaseReason.BELOW_HOLD_LIMIT))
    }

    def "releaseReservationsBelowHoldLimit returns #expectedStatus and schedules no task when #scenario"() {
        given:
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(breachProfileId).balanceReservationId(77L).closedAt(closedAt).build())
        when:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/release-below-limit")
                .headers(getBackofficeHeaders(role))
                .exchange()
                .expectStatus().isEqualTo(expectedStatus)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name(), null, 1)
        then:
            thrown(ConditionTimeoutException)
        where:
            scenario                                | breachProfileId | closedAt      | role                          | expectedStatus
            "the only breach is closed"             | PROFILE_ID      | Instant.now() | Roles.ROLE_SOUTHEAST_ASIA_DEV | HttpStatus.NOT_FOUND
            "the open breach is on another profile" | PROFILE_ID + 1  | null          | Roles.ROLE_SOUTHEAST_ASIA_DEV | HttpStatus.NOT_FOUND
            "the role is not allowed"               | PROFILE_ID      | null          | Roles.ROLE_SOUTH_ASIA_DEV     | HttpStatus.FORBIDDEN
    }
}
