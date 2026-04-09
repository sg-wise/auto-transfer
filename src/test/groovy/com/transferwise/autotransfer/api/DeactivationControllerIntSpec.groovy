package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.persistence.model.MCADeactivationLog
import org.springframework.http.MediaType
import spock.lang.Shared

import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.doThrow
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify
import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.DEACTIVATE
import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE


class DeactivationControllerIntSpec extends BaseControllerSpec {

    @Shared
    def profileId = 1L

    def "mca activation activates account for user with correct role"() {
        when:
            webTestClient.post()
                .uri("/deactivation/${profileId}/mca/activate").contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
        then:
            verify(balanceLimitService, times(1)).mcaActivate(eq(profileId))
    }

    def "mca activation does not activate account when NPE is thrown"() {
        when:
            doThrow(new NullPointerException("lol")).when(balanceLimitService).mcaActivate(eq(profileId))
        then:
            webTestClient.post()
                .uri("/deactivation/${profileId}/mca/activate").contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isNotFound()
    }

    def "mca activation does not activate account when any other exception is thrown"() {
        when:
            doThrow(new IllegalArgumentException("lol")).when(balanceLimitService).mcaActivate(eq(profileId))
        then:
            webTestClient.post()
                .uri("/deactivation/${profileId}/mca/activate").contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().is5xxServerError()
    }

    def "mca activation does not activate account for user with incorrect role"() {
        when:
            webTestClient.post()
                .uri("/deactivation/${profileId}/mca/activate").contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTH_ASIA_DEV))
                .exchange()
                .expectStatus().isForbidden()
        then:
            verify(balanceLimitService, never()).mcaActivate(eq(profileId))
    }

    def "deactivated does not check deactivation status for user with incorrect role"() {
        expect:
            webTestClient.get()
                .uri("/deactivation/${profileId}/mca/latest-log")
                .headers(spiffeAuthMocking.headersFor(Services.NOTIFICATION_SERVICE).rest())
                .exchange()
                .expectStatus().isForbidden()
    }

    def "deactivated returns false for profile that is already activated by auto-transfer"() {
        given:
            doReturn(Optional.of(MCADeactivationLog.builder()
                .profileId(profileId)
                .activationStatus(DEACTIVATE.name()).build()))
                .when(mcaDeactivationLogService)
                .getLatestLog(eq(profileId))
        expect:
            webTestClient.get()
                .uri("/deactivation/${profileId}/mca/latest-log")
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json("{\"isMcaDeactivatedByAutoTransfer\":true}")
    }

    def "deactivated returns true for profile that was deactivated by auto-transfer"() {
        given:
            doReturn(Optional.of(MCADeactivationLog.builder()
                .profileId(profileId)
                .activationStatus(ACTIVATE.name()).build()))
                .when(mcaDeactivationLogService)
                .getLatestLog(eq(profileId))
        expect:
            webTestClient.get()
                .uri("/deactivation/${profileId}/mca/latest-log")
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json("{\"isMcaDeactivatedByAutoTransfer\":false}")
    }

    def "deactivated returns false for profile that was not deactivated by auto-transfer"() {
        given:
            doReturn(Optional.empty()).when(mcaDeactivationLogService).getLatestLog(eq(profileId))
        expect:
            webTestClient.get()
                .uri("/deactivation/${profileId}/mca/latest-log")
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isNoContent()
    }

    def "mca deactivation deactivates account for user with correct role"() {
        when:
            webTestClient.post()
                .uri("/deactivation/${profileId}/mca/deactivate").contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
        then:
            verify(balanceLimitService, times(1)).performDeactivationWithoutNotification(eq(profileId))
    }
}
