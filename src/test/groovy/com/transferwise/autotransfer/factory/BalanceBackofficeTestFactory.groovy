package com.transferwise.autotransfer.factory

import com.transferwise.autotransfer.client.balancebackoffice.ReservationResponse
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue

class BalanceBackofficeTestFactory {

    static aReservationResponse(BigDecimal amount, SiteCurrency currency, Long transactionId) {
        ReservationResponse.builder()
            .balanceTransactionId(transactionId)
            .amount(new MoneyValue(amount, currency))
            .build()
    }
}
