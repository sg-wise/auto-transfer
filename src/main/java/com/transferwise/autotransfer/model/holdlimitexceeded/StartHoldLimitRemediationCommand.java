package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.transferwise.fx.payment.SiteCurrency;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotNull;

public record StartHoldLimitRemediationCommand(@NotNull Long profileId, @NotNull BigDecimal launchpadTaskAmountValue, @NotNull SiteCurrency launchpadTaskAmountCurrency, Long transferId, boolean shouldReserveFunds) {
    public StartHoldLimitRemediationCommand(Long profileId, BigDecimal launchpadTaskAmountValue, SiteCurrency launchpadTaskAmountCurrency) {
        this(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, null, false);
    }
}
