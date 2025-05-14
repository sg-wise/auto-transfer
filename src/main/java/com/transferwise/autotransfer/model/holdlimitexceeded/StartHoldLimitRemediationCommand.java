package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.transferwise.fx.payment.SiteCurrency;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record StartHoldLimitRemediationCommand(@NotNull Long profileId, @NotNull BigDecimal launchpadTaskAmountValue, @NotNull SiteCurrency launchpadTaskAmountCurrency, Long transferId, Long depositEventBalanceId, Long depositEventGroupId, @NotNull UUID reservationUUID) {
}
