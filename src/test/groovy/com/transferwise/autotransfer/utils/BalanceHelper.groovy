package com.transferwise.autotransfer.utils

import com.transferwise.balance.presentation.api.models.AccountState
import com.transferwise.balance.presentation.api.models.AccountType
import com.transferwise.balance.presentation.api.models.Balance
import com.transferwise.balance.presentation.api.models.MultiCurrencyAccount
import com.transferwise.balance.presentation.api.models.MultiCurrencyAccountsResponse
import com.transferwise.balance.presentation.api.models.Presentation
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
            BalanceTypeValue balanceType,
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
                balanceType as String,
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
            Long groupId = 1L,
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
                groupId,
                null
        )
    }

    static MultiCurrencyAccount makeMultiCurrencyAccount(
        Long groupId,
        String accountType = "KID",
        BigDecimal totalWorthValue = BigDecimal.valueOf(1000),
        SiteCurrency totalWorthCurrency = SiteCurrency.SGD
    ) {
        def now = Instant.now()
        return new MultiCurrencyAccount(
            groupId,
            new Presentation("name", SiteCurrency.SGD, new IconValue("kid", "child")),
            new AccountType(accountType),
            AccountState.ACTIVE, // state
            new MoneyValue(totalWorthValue, totalWorthCurrency),
            [], // balances
            [], // owners
            now, // creationTime
            now  // modificationTime
        )
    }

    static MultiCurrencyAccount makeMultiCurrencyAccountWithBalances(
        Long groupId,
        String accountType = "KID",
        BigDecimal totalWorthValue = BigDecimal.valueOf(1000),
        SiteCurrency totalWorthCurrency = SiteCurrency.SGD,
        List<Balance> balances = []
    ) {
        def now = Instant.now()
        return new MultiCurrencyAccount(
            groupId,
            new Presentation("name", SiteCurrency.SGD, new IconValue("kid", "child")),
            new AccountType(accountType),
            AccountState.ACTIVE, // state
            new MoneyValue(totalWorthValue, totalWorthCurrency),
            balances,
            [], // owners
            now, // creationTime
            now  // modificationTime
        )
    }

    static Balance makeBalance(
        Long balanceId,
        SiteCurrency currency,
        BigDecimal availableAmount
    ) {
        def balance = new Balance()
        balance.id = balanceId
        balance.currency = currency
        balance.availableAmount = new MoneyValue(availableAmount, currency)
        balance.reservedAmount = new MoneyValue(BigDecimal.ZERO, currency)
        return balance
    }

    static MultiCurrencyAccountsResponse makeMultiCurrencyAccountsResponse(
        List<MultiCurrencyAccount> allMca = List.of()
    ) {
        return new MultiCurrencyAccountsResponse(
            allMca
        )
    }
}

