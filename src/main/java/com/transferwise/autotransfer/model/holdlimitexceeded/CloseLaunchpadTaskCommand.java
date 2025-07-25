package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason;
import reactor.util.annotation.NonNull;

public record CloseLaunchpadTaskCommand(@NonNull Long launchpadTaskId, LaunchpadTaskClosingReason closingReason) {

    public CloseLaunchpadTaskCommand(@NonNull Long launchpadTaskId) {
        this(launchpadTaskId, null);
    }

}
