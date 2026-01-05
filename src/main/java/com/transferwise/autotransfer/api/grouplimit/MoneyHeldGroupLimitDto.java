package com.transferwise.autotransfer.api.grouplimit;

import com.transferwise.fx.payment.SiteCurrency;

import java.math.BigDecimal;

public record MoneyHeldGroupLimitDto(String groupType, String currencyIso3, BigDecimal limitAmount, BigDecimal moneyHeldInLimitCurrency) {
}
