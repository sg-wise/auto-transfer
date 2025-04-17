package com.transferwise.autotransfer.client.mmruleexecutor;

import com.transferwise.autotransfer.model.Money;

public interface InternalMmRuleExecutorClient {
    Money getProfileLimit(Long profileId, String limitKey);
}
