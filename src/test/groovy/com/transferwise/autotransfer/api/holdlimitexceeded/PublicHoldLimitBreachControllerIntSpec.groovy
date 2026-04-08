package com.transferwise.autotransfer.api.holdlimitexceeded

import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.domainauthorization.interfaces.Permission
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import java.time.Instant
import java.time.temporal.ChronoUnit

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.doNothing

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
            // Open breach - should not be returned
            holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .closedAt(null)
                    .build()
            )
            // Closed breach - should be returned
            def closedBreach = holdLimitBreachRepository.save(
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
                .jsonPath("\$[0].id").isEqualTo(closedBreach.getId().toInteger())
                .jsonPath("\$[0].state").isEqualTo("CLOSED")
    }

    @Unroll
    def "getHoldLimitBreaches filters by #scenario"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            // Closed breach with RESERVATION_RELEASED - matches closing_reason=AUTOMATICALLY_RESOLVED
            def reservationReleasedBreach = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.RESERVATION_RELEASED)
                    .amount(BigDecimal.valueOf(50))
                    .currency("USD")
                    .build()
            )
            // Closed breach with ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT - matches closing_reason=MANUALLY_RESOLVED
            def oneTimeRefundBreach = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(2L)
                    .closedAt(Instant.now())
                    .closingReason(HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT)
                    .amount(BigDecimal.valueOf(300))
                    .currency("SGD")
                    .build()
            )
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?${queryParams}")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("\$.length()").isEqualTo(1)
                .jsonPath("\$[0].id").isEqualTo(expectedBreach(reservationReleasedBreach, oneTimeRefundBreach).getId().toInteger())
                .jsonPath("\$[0].${expectedField}").isEqualTo(expectedValue)
        where:
            scenario                                               | queryParams                                          | expectedBreach  | expectedField   | expectedValue
            "closing_reason AUTOMATICALLY_RESOLVED"               | "closing_reason=AUTOMATICALLY_RESOLVED"              | { r, o -> r }   | "closingReason" | "AUTOMATICALLY_RESOLVED"
            "closing_reason MANUALLY_RESOLVED"                    | "closing_reason=MANUALLY_RESOLVED"                   | { r, o -> o }   | "closingReason" | "MANUALLY_RESOLVED"
            "state CLOSED and closing_reason AUTOMATICALLY_RESOLVED" | "state=CLOSED&closing_reason=AUTOMATICALLY_RESOLVED" | { r, o -> r } | "closingReason" | "AUTOMATICALLY_RESOLVED"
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

    @Unroll
    def "getHoldLimitBreaches returns 400 for invalid #paramName enum value"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
        expect:
            webTestClient.get()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach?${queryParam}")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("\$.type").isEqualTo("/errors/types/validation")
                .jsonPath("\$.status").isEqualTo(400)
                .jsonPath("\$.errors[0].code").isEqualTo("parameter_invalid_type_mismatch")
                .jsonPath("\$.errors[0].ref").isEqualTo(paramName)
        where:
            paramName        | queryParam
            "state"          | "state=INVALID_STATE"
            "closing_reason" | "closing_reason=INVALID_REASON"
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

    def "closeHoldLimitBreach returns 204 and schedules transfer task and close launchpad task"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            def breach = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .amount(BigDecimal.valueOf(100))
                    .currency("MYR")
                    .build()
            )
            doNothing().when(taskServiceClient).saveTask(any())
            testTasksService.interceptNewTasks {
                it ->
                    {
                        return (it.getType() == TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name() || it.getType() == TaskType.CLOSE_LAUNCHPAD_TASK.name())
                    }
            }
        when:
            webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach/${breach.getId()}")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .bodyValue([state: "CLOSED", targetRecipientId: 9999])
                .exchange()
                .expectStatus().isNoContent()
        then: "transfer task and close launchpad task are enqueued with correct parameters"
            testTasksService.getInterceptedNewTasks().size() == 2

            def transferTask = testTasksService.getInterceptedNewTasks().find { it.type == TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name() }
            def closeLaunchpadTask = testTasksService.getInterceptedNewTasks().find { it.type == TaskType.CLOSE_LAUNCHPAD_TASK.name() }

            def transferCommand = jsonConverter.toObject(transferTask.getData(), TransferFromBalanceReservationCommand.class)
            transferCommand.profileId() == PROFILE_ID
            transferCommand.balanceReservationId() == breach.getBalanceReservationId()
            transferCommand.recipientId() == 9999L

            closeLaunchpadTask.getTaskId().toString() == UUID.nameUUIDFromBytes(("close-launchpad-task-" + "complete-hold-limit-remediation" + breach.getId()).getBytes()).toString()
    }

    @Unroll
    def "closeHoldLimitBreach returns 400 for #scenario"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            def breach = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .closedAt(closedAt)
                    .closingReason(closingReason)
                    .build()
            )
        when:
            webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach/${breach.getId()}")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .bodyValue(body)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("\$.type").isEqualTo("/errors/types/validation")
                .jsonPath("\$.status").isEqualTo(400)
                .jsonPath("\$.errors[0].code").isEqualTo(expectedErrorCode)
                .jsonPath("\$.errors[0].ref").isEqualTo(expectedRef)
        then:
            testTaskHelper.getTasks(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null).isEmpty()
            testTaskHelper.getTasks(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null).isEmpty()
            def unchangedBreach = holdLimitBreachRepository.findHoldLimitBreachById(breach.getId())
            if(closedAt != null) {
                unchangedBreach.getClosedAt().truncatedTo(ChronoUnit.MICROS) == closedAt.truncatedTo(ChronoUnit.MICROS)
            }
            unchangedBreach.getClosingReason() == closingReason
        where:
            scenario         | body                                       | closedAt      | closingReason                                           | expectedErrorCode   | expectedRef
            "state is OPEN"  | [state: "OPEN", targetRecipientId: 9999]   | null          | null                                                    | "invalid_value"     | "state"
            "missing state"  | [targetRecipientId: 9999]                  | null          | null                                                    | "parameter_missing" | "state"
            "already closed" | [state: "CLOSED", targetRecipientId: 9999] | Instant.now() | HoldLimitBreachClosingReason.RESERVATION_RELEASED       | "invalid_value"     | "holdLimitBreachId"
    }

    def "closeHoldLimitBreach returns 403 when breach is owned by another profile"() {
        given:
            testAuthorizationService.expectProfileAccessAllowed(USER_ID, CLIENT_ID, PROFILE_ID, Permission.BORDERLESS_ACCOUNTS_GET_ACCOUNTS)
            def breach = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID + 1)
                    .balanceReservationId(1L)
                    .build()
            )
        when:
            webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach/${breach.getId()}")
                .headers(getPublicApiHeaders(USER_ID, PROFILE_ID, CLIENT_ID))
                .bodyValue([state: "CLOSED", targetRecipientId: 9999])
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("\$.type").isEqualTo("/errors/types/access")
                .jsonPath("\$.status").isEqualTo(403)
                .jsonPath("\$.code").isEqualTo("forbidden")
        then:
            testTaskHelper.getTasks(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null).isEmpty()
            testTaskHelper.getTasks(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null).isEmpty()
            def unchangedBreach = holdLimitBreachRepository.findHoldLimitBreachById(breach.getId())
            unchangedBreach.getClosedAt() == null
            unchangedBreach.getClosingReason() == null
    }

    def "closeHoldLimitBreach returns 403 when no auth token is provided"() {
        given:
            def breach = holdLimitBreachRepository.save(
                HoldLimitBreach.builder()
                    .profileId(PROFILE_ID)
                    .balanceReservationId(1L)
                    .build()
            )
        when:
            webTestClient.post()
                .uri("/v1/profiles/${PROFILE_ID}/balances/hold-limit-breach/${breach.getId()}")
                .bodyValue([state: "CLOSED", targetRecipientId: 9999])
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("\$.error").isEqualTo("forbidden")
        then:
            testTaskHelper.getTasks(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null).isEmpty()
            testTaskHelper.getTasks(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null).isEmpty()
            def unchangedBreach = holdLimitBreachRepository.findHoldLimitBreachById(breach.getId())
            unchangedBreach.getClosedAt() == null
            unchangedBreach.getClosingReason() == null
    }
}
