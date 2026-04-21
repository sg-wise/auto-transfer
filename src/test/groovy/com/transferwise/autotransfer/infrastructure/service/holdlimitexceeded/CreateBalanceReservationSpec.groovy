package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded


import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient
import com.transferwise.autotransfer.client.balancebackoffice.ReservationRequest
import com.transferwise.autotransfer.factory.BalanceBackofficeTestFactory
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

class CreateBalanceReservationSpec extends Specification {

    private static final String RESERVATION_REASON = "HOLD_LIMIT_REMEDIATION";
    private static final String TICKER_URL = "https://transferwise.atlassian.net/browse/AMAT-1528";

    CreateBalanceReservation createBalanceReservation
    BalanceBackofficeClient backofficeClient = Mock()

    def setup() {
        createBalanceReservation = new CreateBalanceReservation(backofficeClient)
    }

    def "reserve works correctly"() {
        given:
            Long profileId = 100L
            BigDecimal amount = BigDecimal.TEN
            SiteCurrency currency = SiteCurrency.MYR
            Long depositEventBalanceId = 1L
            Long depositEventGroupId = 2L
            Long reservationTransactionId = 10L
            String reservationIdempotencyId = "abcd"
        when:
            def result = createBalanceReservation.reserve(profileId, depositEventBalanceId, depositEventGroupId, currency, amount, reservationIdempotencyId)
        then:
            1 * backofficeClient.createReservation(profileId, _, _) >> { args ->
                ReservationRequest command = args[1] as ReservationRequest
                assert command.reason == RESERVATION_REASON
                assert command.ticketUrl == TICKER_URL
                assert command.amount == new MoneyValue(amount, currency)
                assert command.allowedBalanceIds.size() == 1
                assert command.allowedBalanceIds[0] == depositEventBalanceId
                assert command.allowedSources.size() == 0
                assert command.skipLimitCheck

                return BalanceBackofficeTestFactory.aReservationResponse(amount, currency, reservationTransactionId)
            }
            result == reservationTransactionId
    }

    def "reserve fails when balance client throws exception"() {
        given:
            Long profileId = 100L
            BigDecimal amount = BigDecimal.TEN
            SiteCurrency currency = SiteCurrency.MYR
            Long depositEventBalanceId = 1L
            Long depositEventGroupId = 2L
            String reservationIdempotencyId = "abcd"
        when:
            createBalanceReservation.reserve(profileId, depositEventBalanceId, depositEventGroupId, currency, amount, reservationIdempotencyId)
        then:
            1 * backofficeClient.createReservation(profileId, _, _) >> { throw new RuntimeException("Error") }
            thrown(BalanceReservationFailedException)
    }
}
