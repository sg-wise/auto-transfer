package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import java.time.Instant;
import lombok.NonNull;

public record ExcessMoneyCheckCommand(@NonNull Long profileId, @NonNull SiteCurrency excessMoneyCheckCurrency, @NonNull Instant excessMoneyCheckTime, boolean shouldDeactivateImmediately) {
    public ExcessMoneyCheckCommand(Long profileId, SiteCurrency excessMoneyCheckCurrency, Instant excessMoneyCheckTime) {
        this(profileId, excessMoneyCheckCurrency, excessMoneyCheckTime, false);
    }
}
