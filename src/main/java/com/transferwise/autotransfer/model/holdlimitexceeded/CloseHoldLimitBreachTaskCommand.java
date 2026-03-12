package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import reactor.util.annotation.NonNull;

public record CloseHoldLimitBreachTaskCommand(@NonNull Long launchpadTaskId, HoldLimitBreachClosingReason closingReason) {

    public CloseHoldLimitBreachTaskCommand(@NonNull Long launchpadTaskId) {
        this(launchpadTaskId, null);
    }

}
