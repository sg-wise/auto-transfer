package com.transferwise.autotransfer.model.grouplimit;

import com.transferwise.fx.payment.SiteCurrency;

import java.math.BigDecimal;

public record GroupLimit(BigDecimal amount, SiteCurrency currency, String groupType) {
}
