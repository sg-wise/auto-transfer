package com.transferwise.autotransfer.config;

import com.transferwise.profile.interfaces.Profile;

import java.math.BigDecimal;

public interface DynamicLimitAmountProvider {
    BigDecimal getLimitAmount(Profile profile);
    BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile);
}
