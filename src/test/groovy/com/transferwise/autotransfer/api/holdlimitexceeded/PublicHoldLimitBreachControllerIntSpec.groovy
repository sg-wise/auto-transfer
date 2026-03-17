package com.transferwise.autotransfer.api.holdlimitexceeded

import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.domainauthorization.interfaces.Permission

import java.time.Instant

class PublicHoldLimitBreachControllerIntSpec extends BaseControllerSpec {

    private static final Long USER_ID = 1L
    private static final Long PROFILE_ID = 10L
    private static final String CLIENT_ID = "transferwise_web"

    def "getHoldLimitBreaches returns open launchpad tasks for profile"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            def openTask1 = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .build()
            )
            def openTask2 = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(2L)
                    .build()
            )
            // Task for different profile - should not be returned
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID + 1)
                    .balanceReservationId(3L)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$.length()").isEqualTo(2)
                .jsonPath("\$[*].id").value { List ids ->
                    assert ids.containsAll([openTask1.getId().toInteger(), openTask2.getId().toInteger()])
                }
                .jsonPath("\$[*].profileId").value { List profileIds ->
                    assert profileIds.every { it == PROFILE_ID.toInteger() }
                }
                .jsonPath("\$[*].state").value { List states ->
                    assert states.every { it == "OPEN" }
                }
    }

    def "getHoldLimitBreaches filters by state CLOSED"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            // Open task - should not be returned
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .closedAt(null)
                    .build()
            )
            // Closed task - should be returned
            def closedTask = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(2L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.RESERVATION_RELEASED)
                    .amount(BigDecimal.valueOf(50))
                    .currency("USD")
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?state=CLOSED")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$.length()").isEqualTo(1)
                .jsonPath("\$[0].id").isEqualTo(closedTask.getId().toInteger())
                .jsonPath("\$[0].state").isEqualTo("CLOSED")
                .jsonPath("\$[0].amount").isEqualTo(50)
                .jsonPath("\$[0].currency").isEqualTo("USD")
    }

    def "getHoldLimitBreaches filters by state OPEN"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            // Open task - should be returned
            def openTask = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .closedAt(null)
                    .amount(BigDecimal.valueOf(75))
                    .currency("EUR")
                    .build()
            )
            // Closed task - should not be returned
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(2L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.RESERVATION_RELEASED)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?state=OPEN")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$.length()").isEqualTo(1)
                .jsonPath("\$[0].id").isEqualTo(openTask.getId().toInteger())
                .jsonPath("\$[0].state").isEqualTo("OPEN")
                .jsonPath("\$[0].amount").isEqualTo(75)
                .jsonPath("\$[0].currency").isEqualTo("EUR")
    }

    def "getHoldLimitBreaches filters by closing_reason AUTOMATICALLY_RESOLVED"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            // Task with RESERVATION_RELEASED - should be returned
            def autoResolvedTask = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.RESERVATION_RELEASED)
                    .amount(BigDecimal.valueOf(200))
                    .currency("GBP")
                    .build()
            )
            // Task with different reason - should not be returned
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(2L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?closing_reason=AUTOMATICALLY_RESOLVED")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$.length()").isEqualTo(1)
                .jsonPath("\$[0].id").isEqualTo(autoResolvedTask.getId().toInteger())
                .jsonPath("\$[0].closingReason").isEqualTo("AUTOMATICALLY_RESOLVED")
                .jsonPath("\$[0].amount").isEqualTo(200)
                .jsonPath("\$[0].currency").isEqualTo("GBP")
    }

    def "getHoldLimitBreaches filters by closing_reason MANUALLY_RESOLVED"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            // Task with ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT - should be returned
            def manuallyResolvedTask = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT)
                    .amount(BigDecimal.valueOf(300))
                    .currency("SGD")
                    .build()
            )
            // Task with different reason - should not be returned
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(2L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.RESERVATION_RELEASED)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?closing_reason=MANUALLY_RESOLVED")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$.length()").isEqualTo(1)
                .jsonPath("\$[0].id").isEqualTo(manuallyResolvedTask.getId().toInteger())
                .jsonPath("\$[0].closingReason").isEqualTo("MANUALLY_RESOLVED")
                .jsonPath("\$[0].amount").isEqualTo(300)
                .jsonPath("\$[0].currency").isEqualTo("SGD")
    }

    def "getHoldLimitBreaches filters by both state and closing_reason"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            // Matching task - CLOSED and AUTOMATICALLY_RESOLVED
            def matchingTask = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.RESERVATION_RELEASED)
                    .build()
            )
            // Non-matching: OPEN
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(2L)
                    .closedAt(null)
                    .build()
            )
            // Non-matching: CLOSED but different reason
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(3L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?state=CLOSED&closing_reason=AUTOMATICALLY_RESOLVED")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$.length()").isEqualTo(1)
                .jsonPath("\$[0].id").isEqualTo(matchingTask.getId().toInteger())
                .jsonPath("\$[0].state").isEqualTo("CLOSED")
                .jsonPath("\$[0].closingReason").isEqualTo("AUTOMATICALLY_RESOLVED")
    }

    def "getHoldLimitBreaches returns empty list when no launchpad tasks exist for profile"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            // Create task for different profile
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID + 1)
                    .balanceReservationId(1L)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$.length()").isEqualTo(0)
    }

    def "getHoldLimitBreaches returns empty list when no filters match"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            // Create open task
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .closedAt(null)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?state=CLOSED")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$.length()").isEqualTo(0)
    }

    def "getHoldLimitBreaches includes all relevant fields in response"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            def createdAt = Instant.now().minusSeconds(3600)
            def updatedAt = Instant.now().minusSeconds(1800)
            def closedAt = Instant.now()
            def amount = BigDecimal.valueOf(100.5)
            def currency = "GBP"
            def task = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(123L)
                    .createdAt(createdAt)
                    .updatedAt(updatedAt)
                    .closedAt(closedAt)
                    .closingReason(HoldLimitBreachClosingReason.RESERVATION_RELEASED)
                    .amount(amount)
                    .currency(currency)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$[0].id").isEqualTo(task.getId().toInteger())
                .jsonPath("\$[0].profileId").isEqualTo(PROFILE_ID.toInteger())
                .jsonPath("\$[0].state").isEqualTo("CLOSED")
                .jsonPath("\$[0].closingReason").isEqualTo("AUTOMATICALLY_RESOLVED")
                .jsonPath("\$[0].amount").isEqualTo(amount.doubleValue())
                .jsonPath("\$[0].currency").isEqualTo(currency)
                .jsonPath("\$[0].createdAt").exists()
                .jsonPath("\$[0].updatedAt").exists()
    }

    def "getHoldLimitBreaches returns 400 for invalid state parameter"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?state=INVALID_STATE")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("\$.type").isEqualTo("/errors/types/validation")
                .jsonPath("\$.title").isEqualTo("Request Parameter Type Mismatch")
                .jsonPath("\$.status").isEqualTo(400)
                .jsonPath("\$.instance").isEqualTo("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach".toString())
                .jsonPath("\$.errors[0].code").isEqualTo("parameter_invalid_type_mismatch")
                .jsonPath("\$.errors[0].ref").isEqualTo("state")
                .jsonPath("\$.errors[0].detail").isEqualTo("The parameter value is not of the expected type.")
    }

    def "getHoldLimitBreaches returns 400 for invalid closing_reason parameter"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?closing_reason=INVALID_REASON")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("\$.type").isEqualTo("/errors/types/validation")
                .jsonPath("\$.title").isEqualTo("Request Parameter Type Mismatch")
                .jsonPath("\$.status").isEqualTo(400)
                .jsonPath("\$.instance").isEqualTo("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach".toString())
                .jsonPath("\$.errors[0].code").isEqualTo("parameter_invalid_type_mismatch")
                .jsonPath("\$.errors[0].ref").isEqualTo("closing_reason")
                .jsonPath("\$.errors[0].detail").isEqualTo("The parameter value is not of the expected type.")
    }

    def "getHoldLimitBreaches returns 403 when caller does not have access to the profile"() {
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("\$.type").isEqualTo("/errors/types/access")
                .jsonPath("\$.title").isEqualTo("Forbidden")
                .jsonPath("\$.status").isEqualTo(403)
                .jsonPath("\$.code").isEqualTo("forbidden")
    }

    def "getHoldLimitBreaches returns 403 when no auth token is provided"() {
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach")
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("\$.error").isEqualTo("forbidden")
    }
}
