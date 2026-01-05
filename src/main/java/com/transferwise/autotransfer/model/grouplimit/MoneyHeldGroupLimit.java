package com.transferwise.autotransfer.model.grouplimit;

import java.math.BigDecimal;

public record MoneyHeldGroupLimit (GroupLimit groupLimit, BigDecimal moneyHeldInLimitCurrency) {
}
