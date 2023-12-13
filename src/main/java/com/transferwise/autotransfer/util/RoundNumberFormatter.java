package com.transferwise.autotransfer.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;

public class RoundNumberFormatter {
    public String format(BigDecimal amountToFormat) {
        NumberFormat numberFormatter = NumberFormat.getInstance();
        numberFormatter.setMaximumFractionDigits(0);
        numberFormatter.setRoundingMode(RoundingMode.UP);

        return numberFormatter.format(amountToFormat);
    }
}
