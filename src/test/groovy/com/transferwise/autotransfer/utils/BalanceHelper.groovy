package com.transferwise.autotransfer.utils

import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.IconTypeValue
import com.wise.balance.interfaces.vo.IconValue
import com.wise.balance.interfaces.vo.InvestmentStateValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v4.BalanceValue

import java.time.Instant
import java.time.temporal.ChronoUnit

class BalanceHelper {
    static BalanceValue makeBalanceValue(
            BigDecimal value,
            SiteCurrency currency,
            Boolean visible = true,
            Boolean primary = true,
            Boolean investing = false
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
                investing ? InvestmentStateValue.INVESTED.name() : InvestmentStateValue.NOT_INVESTED.name(),
                Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS),
                Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS),
                visible,
                primary,
                1L,
                null
        )
    }

    static BalanceValue makeBalanceValue(
            BigDecimal value,
            SiteCurrency currency,
            Long balanceId,
            Boolean visible = true,
            Boolean primary = true,
            Boolean investing = false
    ) {
        MoneyValue typedAmount = new MoneyValue(value, currency)
        return new BalanceValue(
                balanceId,
                currency,
                typedAmount,
                typedAmount,
                typedAmount,
                typedAmount,
                BalanceTypeValue.STANDARD as String,
                "",
                new IconValue(IconTypeValue.EMOJI.name(), "e"),
                investing ? InvestmentStateValue.INVESTED.name() : InvestmentStateValue.NOT_INVESTED.name(),
                Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS),
                Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS),
                visible,
                primary,
                1L,
                null
        )
    }
}
