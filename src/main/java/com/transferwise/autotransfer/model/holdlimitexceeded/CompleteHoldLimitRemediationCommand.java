package com.transferwise.autotransfer.model.holdlimitexceeded;

import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record CompleteHoldLimitRemediationCommand(@NotNull HoldLimitRemediationMethod method, @NotNull Long launchpadTaskId, Long recipientId,
                                                  String depositPaymentId, Long profileId) {

}
