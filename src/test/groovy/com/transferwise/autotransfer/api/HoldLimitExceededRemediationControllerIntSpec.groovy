package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationDto
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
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
            def reservationUUID = UUID.randomUUID()
            def command = new StartHoldLimitRemediationCommand(PROFILE_ID, amount, currency, 5L, 88L, 77L, reservationUUID)
            when(balanceClient.createWithdrawal(eq(PROFILE_ID), any(), any())).thenReturn(BalanceTestFactory.aWithdrawalResponse(amount, currency, reservationTransactionId))
            when(asiaGatewayClient.getExcessMoneyAccount(eq(PROFILE_ID))).thenReturn(TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID))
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
            def completeHoldLimitRemediationDto = new CompleteHoldLimitRemediationDto(launchpadTask1.getId(), recipientId)
            doReturn(TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID)).when(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID)
        expect:
            webTestClient.post()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/complete").bodyValue(completeHoldLimitRemediationDto)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
    }

    def "getOpenLaunchpadTasksForProfile for actors with correct roles"() {
        given:
            LaunchpadTask launchpadTask1 = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(1L).build())
        expect:
            webTestClient.get()
                .uri("v1/profiles/${PROFILE_ID}/hold-limit-remediation/openedTasks")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$[0].id").isEqualTo(launchpadTask1.getId())
    }
}
