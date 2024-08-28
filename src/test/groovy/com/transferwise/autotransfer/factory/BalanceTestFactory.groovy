package com.transferwise.autotransfer.factory

import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.LedgerTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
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
}
