package com.transferwise.autotransfer.holdlimit

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient
import com.transferwise.autotransfer.client.balancebackoffice.ReservationReleaseStatus
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification

class ReleaseBalanceReservationSpec extends Specification {

    BalanceClient balanceClient = Mock()
    BalanceBackofficeClient balanceBackofficeClient = Mock()
    ReleaseBalanceReservation service = new ReleaseBalanceReservation(balanceClient, balanceBackofficeClient)

    def "completed reservation is not released"() {
        given:
            def reservation = BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.MYR, 3L)
            reservation.state = 'COMPLETED'
        when:
            def result = service.release(1L, 3L)
        then:
            1 * balanceClient.getBalanceReservation(3L) >> reservation
            0 * balanceBackofficeClient.releaseReservation(_, _)
            result == ReservationReleaseStatus.COMPLETED
    }

    def "non-completed reservation is passed to balance-backoffice"() {
        given:
            def reservation = BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.MYR, 3L)
            reservation.state = state
        when:
            def result = service.release(1L, 3L)
        then:
            1 * balanceClient.getBalanceReservation(3L) >> reservation
            1 * balanceBackofficeClient.releaseReservation(1L, 3L) >> ReservationReleaseStatus.RELEASED
            result == ReservationReleaseStatus.RELEASED
        where:
            state << ['PENDING', 'CANCELLED', 'REVERSED']
    }

    def "balance lookup failure prevents release"() {
        when:
            service.release(1L, 3L)
        then:
            1 * balanceClient.getBalanceReservation(3L) >> { throw new IllegalStateException('balance unavailable') }
            0 * balanceBackofficeClient.releaseReservation(_, _)
            thrown(IllegalStateException)
    }

    def "missing reservation prevents release"() {
        when:
            service.release(1L, 3L)
        then:
            1 * balanceClient.getBalanceReservation(3L) >> null
            0 * balanceBackofficeClient.releaseReservation(_, _)
            def exception = thrown(IllegalStateException)
            exception.message == 'Balance reservation not found for balanceReservationId: 3'
    }
}
