package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import java.time.Instant;
import lombok.NonNull;

public record ExcessMoneyCheckCommand(@NonNull Long profileId, @NonNull SiteCurrency excessMoneyCheckCurrency, @NonNull Instant excessMoneyCheckTime) {

}
