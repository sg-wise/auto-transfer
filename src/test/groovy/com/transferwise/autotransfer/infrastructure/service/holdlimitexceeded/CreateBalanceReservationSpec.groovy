package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.command.CreateWithdrawalCommand
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

class CreateBalanceReservationSpec extends Specification {

    CreateBalanceReservation createBalanceReservation
    BalanceClient balanceClient = Mock()

    def setup() {
        createBalanceReservation = new CreateBalanceReservation(balanceClient)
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
            1 * balanceClient.createWithdrawal(profileId, _, _) >> { args ->
                CreateWithdrawalCommand command = args[2] as CreateWithdrawalCommand
                assert command.amount == Optional.of(new MoneyValue(amount, currency))
                assert command.allowedBalanceIds.size() == 1
                assert command.allowedBalanceIds[0] == depositEventBalanceId
                assert command.allowedSources.size() == 1
                assert command.allowedSources[0] == currency

                return BalanceTestFactory.aWithdrawalResponse(amount, currency, reservationTransactionId)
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
            1 * balanceClient.createWithdrawal(profileId, _, _) >> { throw new RuntimeException("Error") }
            thrown(BalanceReservationFailedException)
    }
}
