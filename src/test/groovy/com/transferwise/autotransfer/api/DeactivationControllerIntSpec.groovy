package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.Permissions
import org.springframework.http.MediaType
import spock.lang.Shared

import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doThrow
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class DeactivationControllerIntSpec extends BaseControllerSpec {

    @Shared
    def profileId = 1L

    def "mca activation activates account for user with correct role"() {
        when:
            webTestClient.post()
                .uri("/deactivation/${profileId}/mca/activate").contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTHEAST_ASIA_DEV))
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
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isNotFound()
    }

    def "mca activation does not activate account when any other exception is thrown"() {
        when:
            doThrow(new IllegalArgumentException("lol")).when(balanceLimitService).mcaActivate(eq(profileId))
        then:
            webTestClient.post()
                .uri("/deactivation/${profileId}/mca/activate").contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().is5xxServerError()
    }

    def "mca activation does not activate account for user with incorrect role"() {
        when:
            webTestClient.post()
                .uri("/deactivation/${profileId}/mca/activate").contentType(MediaType.APPLICATION_JSON)
                .headers(getBackofficeHeaders(Permissions.ROLE_SOUTH_ASIA_DEV))
                .exchange()
                .expectStatus().isForbidden()
        then:
            verify(balanceLimitService, never()).mcaActivate(eq(profileId))
    }
}
