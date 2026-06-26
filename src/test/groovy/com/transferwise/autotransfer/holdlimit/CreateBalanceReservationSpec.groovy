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

    def "reserve creates hold limit reservation request"() {
        given:
            def profileId = 100L
            def balanceId = 1L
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
                assert request.allowedBalanceIds() == [balanceId]
                assert request.groupId() == groupId
                assert request.allowedSources().isEmpty()
                assert request.disallowedSources().isEmpty()
                assert request.skipLimitCheck()
                BalanceBackofficeTestFactory.aReservationResponse(amount, currency, reservationTransactionId)
            }
            result == reservationTransactionId
    }

    def "reserve propagates balance backoffice exception"() {
        given:
            def failure = new RuntimeException("backoffice failed")

        when:
            createBalanceReservation.reserve(100L, 1L, 2L, SiteCurrency.MYR, BigDecimal.TEN, "reservation-1")

        then:
            1 * balanceBackofficeClient.createReservation(_, _, _) >> { throw failure }
            def exception = thrown(RuntimeException)
            exception.is(failure)
    }
}
