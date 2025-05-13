package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class HoldLimitExceededRemediationControllerIntSpec extends BaseControllerSpec {

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def "manual startRemediation endpoint processes OpenLaunchpadTaskCommand for actors with correct roles"() {
        given:
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(10L, BigDecimal.TEN, SiteCurrency.MYR, 5L, false)
        expect:
            webTestClient.post()
                .uri("hold-limit-exceeded/v1/manual/remediation/start").bodyValue(startHoldLimitRemediationCommand)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
            verify(startHoldLimitRemediation, times(1)).execute(startHoldLimitRemediationCommand)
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

    def "getOpenLaunchpadTasksForProfile for actors with correct roles"() {
        given:
            def profileId = 10L
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, BigDecimal.TEN, SiteCurrency.MYR, 5L, false)
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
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
