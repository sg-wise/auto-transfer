package com.transferwise.autotransfer.factory

import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.response.WithdrawalResponse
import com.wise.balance.interfaces.vo.LedgerTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.TransactionStateValue
import com.wise.balance.interfaces.vo.TransactionTypeValue
import com.wise.balance.interfaces.vo.v1.BalanceValue

class BalanceTestFactory {
    static BalanceValue aBalanceValue() {
        BalanceValue.builder()
            .id(1L)
            .currency(SiteCurrency.GBP)
            .amount(new MoneyValue(10.0, SiteCurrency.GBP))
            .balanceType(LedgerTypeValue.AVAILABLE)
            .reservedAmount(new MoneyValue(0.0, SiteCurrency.GBP))
            .build()
    }

    static aWithdrawalResponse(BigDecimal amount, SiteCurrency currency, Long transactionId) {
        WithdrawalResponse.builder()
            .type(TransactionTypeValue.WITHDRAWAL)
            .state(TransactionStateValue.PENDING)
            .transactionId(transactionId)
            .amount(new MoneyValue(amount, currency))
            .debits(Collections.emptyList())
            .build()
    }
}
