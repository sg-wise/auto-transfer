package com.transferwise.autotransfer.model.holdlimitexceeded;

import jakarta.validation.constraints.NotNull;

public record CompleteHoldLimitRemediationDto(Long launchpadTaskId, @NotNull Long recipientId) {

}
