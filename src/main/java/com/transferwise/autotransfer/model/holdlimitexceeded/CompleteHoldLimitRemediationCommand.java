package com.transferwise.autotransfer.model.holdlimitexceeded;

import jakarta.validation.constraints.NotNull;

public record CompleteHoldLimitRemediationCommand(@NotNull Long launchpadTaskId, @NotNull Long recipientId) {

}
