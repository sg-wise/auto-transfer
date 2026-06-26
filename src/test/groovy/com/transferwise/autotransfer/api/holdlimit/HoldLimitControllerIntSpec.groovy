package com.transferwise.autotransfer.api.holdlimit

import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionCommand
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand
import com.transferwise.autotransfer.holdlimit.model.HoldLimitTransferFromBalanceReservationCommand
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import org.springframework.http.MediaType

import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.post
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class HoldLimitControllerIntSpec extends BaseControllerSpec {

    private static final Long PROFILE_ID = 123L
    private static final String WIREMOCK_ENDPOINT_TEST_PREFIX = "/balance-backoffice"
    private static final String RUN_AFTER_TIME = "2099-01-01T00:00:00Z"
    private static final UUID TRANSFER_TASK_ID = UUID.fromString("11111111-1111-1111-1111-111111111111")
    private static final UUID CONVERSION_TASK_ID = UUID.fromString("22222222-2222-2222-2222-222222222222")
    private static final UUID CONVERSION_WITH_TRANSFER_TASK_ID = UUID.fromString("33333333-3333-3333-3333-333333333333")
    private static final UUID REFUND_TASK_ID = UUID.fromString("44444444-4444-4444-4444-444444444444")

    def "create balance reservation endpoint returns reservation id for cumulative limit service"() {
        given:
            def reservationId = 999L
            def response = [
                balanceTransactionId: reservationId,
                amount              : new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.SGD),
                reason              : "HOLD_LIMIT_REMEDIATION"
            ]
            wireMockServer.stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${PROFILE_ID}/reservations"))
                .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(response))))

        expect:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/balance-reservations")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .bodyValue([
                    balanceId               : 111L,
                    groupId                 : 222L,
                    reservationCurrency     : SiteCurrency.SGD.name(),
                    reservationAmount       : 100,
                    reservationIdempotencyId: "reservation-1"
                ])
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath('$.balanceReservationId').isEqualTo(reservationId.intValue())
    }

    def "create balance reservation endpoint rejects missing balance source identifiers"() {
        expect:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/balance-reservations")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .bodyValue(requestBody)
                .exchange()
                .expectStatus().isBadRequest()

        where:
            requestBody << [
                [
                    groupId                 : 222L,
                    reservationCurrency     : SiteCurrency.SGD.name(),
                    reservationAmount       : 100,
                    reservationIdempotencyId: "reservation-1"
                ],
                [
                    balanceId               : 111L,
                    reservationCurrency     : SiteCurrency.SGD.name(),
                    reservationAmount       : 100,
                    reservationIdempotencyId: "reservation-1"
                ]
            ]
    }

    def "transfer from balance reservation endpoint schedules hold limit task"() {
        when:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/transfers/from-balance-reservation")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .bodyValue([
                    recipientId         : 456L,
                    balanceReservationId: 789L,
                    runAfterTime        : RUN_AFTER_TIME,
                    idempotencyId       : TRANSFER_TASK_ID.toString()
                ])
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath('$.taskId').isEqualTo(TRANSFER_TASK_ID.toString())

        then:
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_TRANSFER_FROM_BALANCE_RESERVATION.name(), null, 1)
            tasks.size() == 1
            tasks[0].id == TRANSFER_TASK_ID
            def command = jsonConverter.toObject(tasks[0].data, HoldLimitTransferFromBalanceReservationCommand)
            command.profileId() == PROFILE_ID
            command.recipientId() == 456L
            command.balanceReservationId() == 789L
    }

    def "auto conversion endpoint schedules hold limit task with optional transfer id"() {
        when:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/auto-conversions")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .bodyValue([
                    userId         : 321L,
                    sourceBalanceId: 654L,
                    sourceAmount   : 10.5,
                    sourceCurrency : SiteCurrency.USD.name(),
                    targetCurrency : SiteCurrency.EUR.name(),
                    runAfterTime    : RUN_AFTER_TIME,
                    idempotencyId  : CONVERSION_TASK_ID.toString()
                ])
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath('$.taskId').isEqualTo(CONVERSION_TASK_ID.toString())

        then:
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_AUTO_CONVERSION.name(), null, 1)
            tasks.size() == 1
            tasks[0].id == CONVERSION_TASK_ID
            def command = jsonConverter.toObject(tasks[0].data, HoldLimitAutoConversionCommand)
            command.profileId() == PROFILE_ID
            command.userId() == 321L
            command.sourceBalanceId() == 654L
            command.amount() == BigDecimal.valueOf(10.5)
            command.currency() == SiteCurrency.USD
            command.targetCurrency() == SiteCurrency.EUR
            command.transferId() == null
    }

    def "auto conversion endpoint schedules hold limit task with transfer id when provided"() {
        when:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/auto-conversions")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .bodyValue([
                    userId         : 321L,
                    sourceBalanceId: 654L,
                    sourceAmount   : 10.5,
                    sourceCurrency : SiteCurrency.USD.name(),
                    targetCurrency : SiteCurrency.EUR.name(),
                    transferId     : "12345",
                    runAfterTime    : RUN_AFTER_TIME,
                    idempotencyId  : CONVERSION_WITH_TRANSFER_TASK_ID.toString()
                ])
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath('$.taskId').isEqualTo(CONVERSION_WITH_TRANSFER_TASK_ID.toString())

        then:
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_AUTO_CONVERSION.name(), null, 1)
            tasks.size() == 1
            tasks[0].id == CONVERSION_WITH_TRANSFER_TASK_ID
            def command = jsonConverter.toObject(tasks[0].data, HoldLimitAutoConversionCommand)
            command.profileId() == PROFILE_ID
            command.userId() == 321L
            command.sourceBalanceId() == 654L
            command.amount() == BigDecimal.valueOf(10.5)
            command.currency() == SiteCurrency.USD
            command.targetCurrency() == SiteCurrency.EUR
            command.transferId() == "12345"
    }

    def "refund endpoint schedules generic hold limit refund task"() {
        when:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/refunds")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .bodyValue([
                    transferIdToRefund : 987L,
                    balanceReservationId: 654L,
                    runAfterTime        : RUN_AFTER_TIME,
                    idempotencyId       : REFUND_TASK_ID.toString()
                ])
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath('$.taskId').isEqualTo(REFUND_TASK_ID.toString())

        then:
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_REFUND.name(), null, 1)
            tasks.size() == 1
            tasks[0].id == REFUND_TASK_ID
            def command = jsonConverter.toObject(tasks[0].data, HoldLimitRefundCommand)
            command.profileId() == PROFILE_ID
            command.transferIdToRefund() == 987L
            command.balanceReservationId() == 654L
    }

    def "mca deactivate endpoint delegates to hold limit deactivation service"() {
        expect:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/mca/deactivate")
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .exchange()
                .expectStatus().isOk()
            verify(balanceLimitService, times(1)).performDeactivation(eq(PROFILE_ID))
    }

    def "hold limit endpoints reject unauthorized services"() {
        expect:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/refunds")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
                .bodyValue([
                    transferIdToRefund : 987L,
                    balanceReservationId: 654L,
                    runAfterTime        : RUN_AFTER_TIME,
                    idempotencyId       : REFUND_TASK_ID.toString()
                ])
                .exchange()
                .expectStatus().isForbidden()
    }

    def "hold limit endpoints validate request body"() {
        expect:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/refunds")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .bodyValue([
                    transferIdToRefund : 987L,
                    balanceReservationId: 654L,
                    runAfterTime        : RUN_AFTER_TIME,
                    idempotencyId       : ""
                ])
                .exchange()
                .expectStatus().isBadRequest()
    }

    def cleanup() {
        testTaskHelper.resetTasks()
        wireMockServer.resetAll()
    }
}
