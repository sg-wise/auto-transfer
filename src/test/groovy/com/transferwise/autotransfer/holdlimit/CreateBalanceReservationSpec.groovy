package com.transferwise.autotransfer.holdlimit

import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient
import com.transferwise.autotransfer.client.balancebackoffice.ReservationRequest
import com.transferwise.autotransfer.factory.BalanceBackofficeTestFactory
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

import java.nio.charset.StandardCharsets

class CreateBalanceReservationSpec extends Specification {

    private static final String RESERVATION_REASON = "HOLD_LIMIT_REMEDIATION"
    private static final String TICKET_URL = "https://transferwise.atlassian.net/browse/ARC-428"

    BalanceBackofficeClient balanceBackofficeClient = Mock()
    CreateBalanceReservation createBalanceReservation

    def setup() {
        createBalanceReservation = new CreateBalanceReservation(balanceBackofficeClient)
    }

    def "reserve creates hold limit reservation request for #scenario"() {
        given:
            def profileId = 100L
            def groupId = 2L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def reservationIdempotencyId = "reservation-1"
            def reservationTransactionId = 10L
            def expectedIdempotencyUuid = UUID.nameUUIDFromBytes(
                ("hold-limit-balance-reservation-" + reservationIdempotencyId).getBytes(StandardCharsets.UTF_8)
            )

        when:
            def result = createBalanceReservation.reserve(
                profileId,
                balanceId,
                groupId,
                allowedBalanceIds,
                currency,
                amount,
                reservationIdempotencyId
            )

        then:
            1 * balanceBackofficeClient.createReservation(profileId, _ as ReservationRequest, expectedIdempotencyUuid) >> { args ->
                ReservationRequest request = args[1] as ReservationRequest
                assert request.reason() == RESERVATION_REASON
                assert request.ticketUrl() == TICKET_URL
                assert request.amount() == new MoneyValue(amount, currency)
                assert request.allowedBalanceIds() == expectedBalanceIds
                assert request.groupId() == groupId
                assert request.allowedSources().isEmpty()
                assert request.disallowedSources().isEmpty()
                assert request.skipLimitCheck()
                BalanceBackofficeTestFactory.aReservationResponse(amount, currency, reservationTransactionId)
            }
            result == reservationTransactionId

        where:
            scenario                           | balanceId | allowedBalanceIds | expectedBalanceIds
            "a single balance"                 | 1L        | null              | [1L]
            "a single balance with an empty list" | 1L     | []                | [1L]
            "multiple allowed balances"        | null      | [3L, 4L]          | [3L, 4L]
            "allowed balances taking priority" | 1L        | [3L, 4L]          | [3L, 4L]
    }

    def "reserve rejects missing balance source identifiers without calling balance backoffice"() {
        when:
            createBalanceReservation.reserve(100L, null, 2L, allowedBalanceIds, SiteCurrency.MYR, BigDecimal.TEN, "reservation-1")

        then:
            def exception = thrown(IllegalArgumentException)
            exception.message == "at least one of balanceId or allowedBalanceIds should be provided"
            0 * balanceBackofficeClient._

        where:
            allowedBalanceIds << [null, []]
    }

    def "reserve propagates balance backoffice exception"() {
        given:
            def failure = new RuntimeException("backoffice failed")

        when:
            createBalanceReservation.reserve(100L, 1L, 2L, null, SiteCurrency.MYR, BigDecimal.TEN, "reservation-1")

        then:
            1 * balanceBackofficeClient.createReservation(_, _, _) >> { throw failure }
            def exception = thrown(RuntimeException)
            exception.is(failure)
    }
}
