package com.transferwise.autotransfer.api


import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.reset
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify
import static org.mockito.Mockito.when

class HoldLimitExceededRemediationControllerIntSpec extends BaseControllerSpec {

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def setup() {
        reset(completeHoldLimitRemediation)
    }

    def "manual startRemediation endpoint processes OpenLaunchpadTaskCommand for actors with correct roles"() {
        given:
            def reservationTransactionId = 99L
            def profileId = 10L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def reservationUUID = UUID.randomUUID()
            def command = new StartHoldLimitRemediationCommand(profileId, amount, currency, 5L, 88L, 77L, reservationUUID)
            when(balanceClient.createWithdrawal(eq(profileId), any(), any())).thenReturn(BalanceTestFactory.aWithdrawalResponse(amount, currency, reservationTransactionId))
            when(asiaGatewayClient.getExcessMoneyAccount(eq(profileId))).thenReturn(TestFixtures.aExcessMoneyRefundAccount(profileId))
        expect:
            webTestClient.post()
                .uri("hold-limit-exceeded/v1/manual/remediation/start").bodyValue(command)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
    }

    def "manual completeRemediation endpoint processes CloseLaunchpadTaskCommand for actors with correct roles"() {
        given:
            def completeHoldLimitRemediationCommand = new CompleteHoldLimitRemediationCommand(10L)
        expect:
            webTestClient.post()
                .uri("hold-limit-exceeded/v1/manual/remediation/complete").bodyValue(completeHoldLimitRemediationCommand)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
            verify(completeHoldLimitRemediation, times(1)).execute(completeHoldLimitRemediationCommand)
    }

    def "internal completeRemediation endpoint processes CloseLaunchpadTaskCommand for actors with correct roles"() {
        given:
            def completeHoldLimitRemediationCommand = new CompleteHoldLimitRemediationCommand(10L)
        expect:
            webTestClient.post()
                .uri("hold-limit-exceeded/v1/internal/remediation/complete").bodyValue(completeHoldLimitRemediationCommand)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
            verify(completeHoldLimitRemediation, times(1)).execute(completeHoldLimitRemediationCommand)
    }

    def "getOpenLaunchpadTasksForProfile for actors with correct roles"() {
        given:
            def profileId = 10L
            def launchpadTasks = List.of(LaunchpadTask.builder().profileId(profileId).build())
            doReturn(launchpadTasks).when(launchpadTaskRecordService).getAllOpenLaunchpadTaskForProfileId(profileId)
        expect:
            webTestClient.get()
                .uri("hold-limit-exceeded/v1/profile/${profileId}/getOpenLaunchpadTasks")
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json(jsonConverter.fromObject(launchpadTasks))
    }

}
