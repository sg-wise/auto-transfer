package com.transferwise.autotransfer.client.mmruleexecutor;

import com.transferwise.autotransfer.model.Money;

import java.time.Instant;

public interface InternalMmRuleExecutorClient {
    Money getProfileLimit(Long profileId, String limitKey);

    Instant getProfileLimitExpiryTime(Long profileId, String limitKey);
}
