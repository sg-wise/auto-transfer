package com.transferwise.autotransfer.model.jpydefaultholdinglimitnotif;

import java.time.Instant;

public record StartJpyLimitTrackingActivityCommand(Long profileId, Instant startDatetime, Long transactionId, Long stepId) {
}
