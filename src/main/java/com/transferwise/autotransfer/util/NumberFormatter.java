package com.transferwise.autotransfer.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;

public class NumberFormatter {
    private final boolean useGrouping;

    public NumberFormatter() {
        this.useGrouping = true;
    }

    public NumberFormatter(Boolean useGrouping) {
        this.useGrouping = useGrouping;
    }

    public String twoDecimalPoint(BigDecimal amountToFormat) {
        NumberFormat numberFormatter = NumberFormat.getInstance();
        numberFormatter.setMaximumFractionDigits(2);
        numberFormatter.setGroupingUsed(useGrouping);
        numberFormatter.setRoundingMode(RoundingMode.UP);
        return numberFormatter.format(amountToFormat);
    }
}
