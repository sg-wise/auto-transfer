package com.transferwise.autotransfer.model.jpydefaultholdinglimitnotif;

import java.time.Instant;

public record StopJpyLimitTrackingActivityCommand(Long profileId, Instant endDatetime) {
}
