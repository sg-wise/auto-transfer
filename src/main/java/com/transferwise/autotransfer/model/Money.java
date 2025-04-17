package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import lombok.NonNull;

import java.math.BigDecimal;

public record Money(@NonNull BigDecimal amount, @NonNull SiteCurrency currency) {
    public static Money of(BigDecimal amount, SiteCurrency currency) {
        return new Money(amount, currency);
    }
}
