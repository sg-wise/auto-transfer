package com.transferwise.autotransfer.utils

import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.IconTypeValue
import com.wise.balance.interfaces.vo.IconValue
import com.wise.balance.interfaces.vo.InvestmentStateValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v4.BalanceValue

import java.time.Instant

class BalanceHelper {
    static BalanceValue makeBalanceValue(
            BigDecimal value,
            SiteCurrency currency,
            Boolean visible = true,
            Boolean primary = true
    ) {
        MoneyValue typedAmount = new MoneyValue(value, currency)
        return new BalanceValue(
                1L,
                currency,
                typedAmount,
                typedAmount,
                typedAmount,
                typedAmount,
                BalanceTypeValue.STANDARD as String,
                "",
                new IconValue(IconTypeValue.EMOJI.name(), "e"),
                InvestmentStateValue.DIVESTING.name(),
                Instant.now(),
                Instant.now(),
                visible,
                primary,
                1L
        )
    }
}
