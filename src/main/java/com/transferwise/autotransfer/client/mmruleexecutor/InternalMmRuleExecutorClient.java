package com.transferwise.autotransfer.client.mmruleexecutor;

import java.math.BigDecimal;

public interface InternalMmRuleExecutorClient {
    BigDecimal getProfileLimit(Long profileId, String limitKey);
}
