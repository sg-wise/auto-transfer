package com.transferwise.autotransfer.factory

import com.transferwise.autotransfer.client.helper.TestConstantsHelper
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.response.WithdrawalResponse
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.TransactionStateValue
import com.wise.balance.interfaces.vo.TransactionTypeValue
import com.wise.balance.interfaces.vo.v4.BalanceValue

import java.time.Instant

class BalanceTestFactory {
    static BalanceValue aBalanceValue(SiteCurrency currency = SiteCurrency.GBP) {
        new BalanceValue(
            1L,
            currency,
            new MoneyValue(BigDecimal.ONE, currency),
            new MoneyValue(BigDecimal.ONE, currency),
            new MoneyValue(BigDecimal.ONE, currency),
            new MoneyValue(BigDecimal.ONE, currency),
            "STANDARD",
            null,
            null,
            "NOT_INVESTED",
            Instant.now(),
            Instant.now(),
            true,
            true,
            1L,
            TestConstantsHelper.TEST_BALANCE_RECIPIENT_ID
        )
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
