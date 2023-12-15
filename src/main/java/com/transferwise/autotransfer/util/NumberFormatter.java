package com.transferwise.autotransfer.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;

public class NumberFormatter {
    public String twoDecimalPoint(BigDecimal amountToFormat) {
        NumberFormat numberFormatter = NumberFormat.getInstance();
        numberFormatter.setMaximumFractionDigits(2);
        numberFormatter.setRoundingMode(RoundingMode.UP);

        return numberFormatter.format(amountToFormat);
    }
}
