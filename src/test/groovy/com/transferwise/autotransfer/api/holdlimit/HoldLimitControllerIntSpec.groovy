package com.transferwise.autotransfer.api.holdlimit

import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseHoldLimitBreachTaskCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionCommand
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand
import com.transferwise.autotransfer.holdlimit.model.HoldLimitTransferFromBalanceReservationCommand
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.deposit.api.vo.DepositAccount
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.command.UpdateAccountCommand
import com.wise.balance.interfaces.vo.MoneyValue
import org.mockito.ArgumentCaptor
import org.springframework.http.MediaType

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse
import static com.github.tomakehurst.wiremock.client.WireMock.delete
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.post
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.reset
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify
import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class HoldLimitControllerIntSpec extends BaseControllerSpec {

    private static final Long PROFILE_ID = 123L
    private static final String WIREMOCK_ENDPOINT_TEST_PREFIX = "/balance-backoffice"
    private static final String RUN_AFTER_TIME = "2099-01-01T00:00:00Z"
    private static final UUID TRANSFER_TASK_ID = UUID.fromString("11111111-1111-1111-1111-111111111111")
    private static final UUID CONVERSION_TASK_ID = UUID.fromString("22222222-2222-2222-2222-222222222222")
    private static final UUID CONVERSION_WITH_TRANSFER_TASK_ID = UUID.fromString("33333333-3333-3333-3333-333333333333")
    private static final UUID REFUND_TASK_ID = UUID.fromString("44444444-4444-4444-4444-444444444444")

    def "release balance reservation endpoint releases the specified reservation for cumulative limit service"() {
        given:
            def balanceTransactionId = 999L
            doReturn(BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.SGD, balanceTransactionId))
                .when(balanceClient).getBalanceReservation(balanceTransactionId)
            def upstreamPath = WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${PROFILE_ID}/reservations/${balanceTransactionId}"
            wireMockServer.stubFor(delete(urlEqualTo(upstreamPath)).willReturn(aResponse().withStatus(204)))

        when:
            webTestClient.delete()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/balance-reservations/${balanceTransactionId}")
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath('$.status').isEqualTo('RELEASED')

        then:
            wireMockServer.verify(1, deleteRequestedFor(urlEqualTo(upstreamPath)))
    }

    def "release balance reservation endpoint returns COMPLETED when withdrawal is completed"() {
        given:
            def reservation = BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.SGD, 999L)
            reservation.state = 'COMPLETED'
            doReturn(reservation).when(balanceClient).getBalanceReservation(999L)
        when:
            webTestClient.delete()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/balance-reservations/999")
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .exchange().expectStatus().isOk().expectBody().jsonPath('$.status').isEqualTo('COMPLETED')
        then:
            wireMockServer.verify(0, deleteRequestedFor(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${PROFILE_ID}/reservations/999")))
    }

    def "release balance reservation endpoint rejects calls from other services"() {
        when:
            webTestClient.delete()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/balance-reservations/999")
                .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
                .exchange()
                .expectStatus().isForbidden()

        then:
            wireMockServer.verify(0, deleteRequestedFor(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${PROFILE_ID}/reservations/999")))
    }

    def "release balance reservation endpoint does not report success when balance backoffice fails"() {
        given:
            doReturn(BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.SGD, 999L))
                .when(balanceClient).getBalanceReservation(999L)
            wireMockServer.stubFor(delete(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${PROFILE_ID}/reservations/999"))
                .willReturn(aResponse().withStatus(500)))

        expect:
            webTestClient.delete()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/balance-reservations/999")
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .exchange()
                .expectStatus().is5xxServerError()
    }

    def "create balance reservation endpoint returns reservation id for #scenario"() {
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
                .body([
                    groupId                 : 222L,
                    reservationCurrency     : SiteCurrency.SGD.name(),
                    reservationAmount       : 100,
                    reservationIdempotencyId: "reservation-1"
                ] + balanceSource)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath('$.balanceReservationId').isEqualTo(reservationId.intValue())

        and:
            wireMockServer.verify(1, postRequestedFor(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${PROFILE_ID}/reservations"))
                .withRequestBody(matchingJsonPath('$.allowedBalanceIds', equalToJson(jsonConverter.fromObject(expectedBalanceIds)))))

        where:
            scenario                           | balanceSource                                   | expectedBalanceIds
            "a single balance"                 | [balanceId: 111L]                               | [111L]
            "a single balance with an empty list" | [balanceId: 111L, allowedBalanceIds: []]      | [111L]
            "multiple allowed balances"        | [allowedBalanceIds: [333L, 444L]]                | [333L, 444L]
            "allowed balances taking priority" | [balanceId: 111L, allowedBalanceIds: [333L, 444L]] | [333L, 444L]
    }

    def "create balance reservation endpoint rejects missing balance source identifiers"() {
        expect:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/balance-reservations")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .body(requestBody)
                .exchange()
                .expectStatus().isBadRequest()

        and:
            wireMockServer.verify(0, postRequestedFor(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/profiles/${PROFILE_ID}/reservations")))

        where:
            requestBody << [
                [
                    allowedBalanceIds       : [],
                    groupId                 : 222L,
                    reservationCurrency     : SiteCurrency.SGD.name(),
                    reservationAmount       : 100,
                    reservationIdempotencyId: "reservation-1"
                ],
                [
                    balanceId               : null,
                    allowedBalanceIds       : null,
                    groupId                 : 222L,
                    reservationCurrency     : SiteCurrency.SGD.name(),
                    reservationAmount       : 100,
                    reservationIdempotencyId: "reservation-1"
                ],
                [
                    groupId                 : 222L,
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
                .body([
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
                .body([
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
                .body([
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
                .body([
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

    def "mca activate endpoint activates the MCA for cumulative limit service"() {
        given:
            def accountId = 42L
            def account = DepositAccount.builder().id(accountId).active(false).deprecated(false).build()
            def command = ArgumentCaptor.forClass(UpdateAccountCommand)
            doReturn(true).when(mcaDeactivationLogService).latestLogIsDeactivate(PROFILE_ID)
            doReturn([account]).when(depositAccountClient).getAccounts(PROFILE_ID)

        when:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/mca/activate")
                .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
                .exchange()
                .expectStatus().isOk()
            verify(balanceClient).updateAccount(eq(PROFILE_ID), command.capture())
            verify(depositAccountClient).activateAccount(PROFILE_ID, accountId)
            verify(mcaDeactivationLogService).log(PROFILE_ID, ACTIVATE)

        then:
            command.value.active

        cleanup:
            reset(mcaDeactivationLogService)
    }

    def "mca activate endpoint rejects unauthorized services"() {
        expect:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/mca/activate")
                .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
                .exchange()
                .expectStatus().isForbidden()
    }

    def "hold limit endpoints reject unauthorized services"() {
        expect:
            webTestClient.post()
                .uri("/v1/hold-limit/profiles/${PROFILE_ID}/refunds")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
                .body([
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
                .body([
                    transferIdToRefund : 987L,
                    balanceReservationId: 654L,
                    runAfterTime        : RUN_AFTER_TIME,
                    idempotencyId       : ""
                ])
                .exchange()
                .expectStatus().isBadRequest()
    }

    def "close all breaches requires a recipient ID and CLS access"() {
        expect:
        webTestClient.post().uri('/v1/hold-limit/profiles/101/breaches')
            .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
            .contentType(MediaType.APPLICATION_JSON)
            .exchange().expectStatus().isBadRequest()
        webTestClient.post().uri('/v1/hold-limit/profiles/101/breaches')
            .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
            .contentType(MediaType.APPLICATION_JSON)
            .body(456L)
            .exchange().expectStatus().isForbidden()
    }

    def "CLS can read legacy breaches for a profile"() {
        given:
        def breach = holdLimitBreachRepository.save(HoldLimitBreach.builder()
            .profileId(101L).balanceReservationId(1L).amount(50G).currency('SGD').build())
        holdLimitBreachRepository.save(HoldLimitBreach.builder()
            .profileId(202L).balanceReservationId(2L).amount(25G).currency('SGD').build())

        expect:
        webTestClient.get().uri('/v1/hold-limit/profiles/101/breaches')
            .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
            .exchange().expectStatus().isOk().expectBody()
            .jsonPath('$[0].id').isEqualTo(breach.id.intValue())
            .jsonPath('$[0].profileId').isEqualTo(101)
            .jsonPath('$.length()').isEqualTo(1)
    }

    def "other services cannot access the legacy endpoint"() {
        expect:
        webTestClient.get().uri('/v1/hold-limit/profiles/101/breaches')
            .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
            .exchange().expectStatus().isForbidden()
    }

    def "CLS can close a legacy breach and schedule transfer and closure tasks"() {
        given:
        def breach = holdLimitBreachRepository.save(HoldLimitBreach.builder()
            .profileId(101L).balanceReservationId(789L).amount(50G).currency('SGD').build())
        interceptRemediationTasks()

        when:
        webTestClient.post().uri("/v1/hold-limit/profiles/101/breaches/${breach.id}")
            .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
            .body([state: 'CLOSED', targetRecipientId: 456L])
            .exchange().expectStatus().isNoContent()

        then:
        def tasks = testTasksService.interceptedNewTasks
        tasks.size() == 2
        def transferTask = tasks.find { it.type == TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name() }
        def closeTask = tasks.find { it.type == TaskType.CLOSE_LAUNCHPAD_TASK.name() }
        def transfer = jsonConverter.toObject(transferTask.data, TransferFromBalanceReservationCommand)
        transfer.profileId() == 101L
        transfer.recipientId() == 456L
        transfer.balanceReservationId() == 789L
        def close = jsonConverter.toObject(closeTask.data, CloseHoldLimitBreachTaskCommand)
        close.launchpadTaskId() == breach.id
        close.closingReason() == HoldLimitBreachClosingReason.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT
    }

    def "other services cannot close a legacy breach"() {
        given:
        def breach = holdLimitBreachRepository.save(HoldLimitBreach.builder()
            .profileId(101L).balanceReservationId(789L).build())
        interceptRemediationTasks()

        when:
        webTestClient.post().uri("/v1/hold-limit/profiles/101/breaches/${breach.id}")
            .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
            .body([state: 'CLOSED', targetRecipientId: 456L])
            .exchange().expectStatus().isForbidden()

        then:
        testTasksService.interceptedNewTasks.empty
    }

    def "CLS cannot close a legacy breach for a different profile"() {
        given:
        def breach = holdLimitBreachRepository.save(HoldLimitBreach.builder()
            .profileId(202L).balanceReservationId(789L).build())
        interceptRemediationTasks()

        when:
        webTestClient.post().uri("/v1/hold-limit/profiles/101/breaches/${breach.id}")
            .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
            .body([state: 'CLOSED', targetRecipientId: 456L])
            .exchange().expectStatus().isForbidden().expectBody()
            .jsonPath('$.type').isEqualTo('/errors/types/access')

        then:
        testTasksService.interceptedNewTasks.empty
        holdLimitBreachRepository.findHoldLimitBreachById(breach.id).closedAt == null
    }

    def "closing a legacy breach returns validation problem details for #scenario"() {
        expect:
        webTestClient.post().uri('/v1/hold-limit/profiles/101/breaches/999999999')
            .headers(spiffeAuthMocking.headersFor(Services.CUMULATIVE_LIMIT_SERVICE).rest())
            .body([state: state, targetRecipientId: 456L])
            .exchange().expectStatus().isEqualTo(status).expectBody()
            .jsonPath('$.type').isEqualTo('/errors/types/validation')

        where:
        scenario           | state    | status
        'an invalid state' | 'OPEN'   | 400
        'a missing breach' | 'CLOSED' | 404
    }

    private void interceptRemediationTasks() {
        testTasksService.interceptNewTasks { task ->
            { task.type == TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name() || task.type == TaskType.CLOSE_LAUNCHPAD_TASK.name() }
        }
    }

    def cleanup() {
        testTaskHelper.resetTasks()
        wireMockServer.resetAll()
    }
}
