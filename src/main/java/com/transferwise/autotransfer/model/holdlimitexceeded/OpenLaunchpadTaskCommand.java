package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.wise.service.task.interfaces.Money;
import reactor.util.annotation.NonNull;

public record OpenLaunchpadTaskCommand(@NonNull Long profileId, @NonNull Long balanceReservationId, @NonNull Money launchpadTaskAmount,
                                       Long transferId) {
}
