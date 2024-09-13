package com.transferwise.autotransfer.persistence.model;

import com.transferwise.fx.payment.SiteCurrency;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class ExcessMoneyCheckCommand {
    @NonNull
    private final Long profileId;
    @NonNull
    private final SiteCurrency excessMoneyCheckCurrency;
    @NonNull
    private final Instant excessMoneyCheckTime;
}
