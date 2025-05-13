package com.transferwise.autotransfer.model.holdlimitexceeded;

import reactor.util.annotation.NonNull;

public record CloseLaunchpadTaskCommand(@NonNull Long launchpadTaskId) {

}
