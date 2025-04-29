package com.transferwise.autotransfer.model;

import jakarta.validation.constraints.NotNull;

public record CompleteHoldLimitRemediationCommand(@NotNull Long launchpadTaskId) {

}
