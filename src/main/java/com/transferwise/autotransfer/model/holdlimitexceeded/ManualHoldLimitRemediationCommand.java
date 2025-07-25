package com.transferwise.autotransfer.model.holdlimitexceeded;

import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record ManualHoldLimitRemediationCommand(@NotNull Long profileId, @NotNull Long recipientId, @NotNull Long balanceReservationId) {
}
