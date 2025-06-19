package com.transferwise.autotransfer.model.holdlimitexceeded;

import jakarta.validation.constraints.NotNull;

public record CompleteHoldLimitRemediationCommandDto(
    @NotNull HoldLimitRemediationMethod holdLimitRemediationMethod,
    Long launchpadTaskId,
    Long recipientId,
    String depositPaymentId
) {
}
