package com.transferwise.autotransfer.model.grouplimit;

import java.math.BigDecimal;

public record MoneyHeldGroupLimit (GroupLimit groupLimit, BigDecimal moneyHeldInLimitCurrency, Long groupId) {
    public MoneyHeldGroupLimit(GroupLimit groupLimit, BigDecimal moneyHeldInLimitCurrency) {
        this(groupLimit, moneyHeldInLimitCurrency, null);
    }
}
