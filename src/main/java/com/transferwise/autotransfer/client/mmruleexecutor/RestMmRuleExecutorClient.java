package com.transferwise.autotransfer.client.mmruleexecutor;

import com.transferwise.autotransfer.model.Money;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.mmruleexecutor.client.MmRuleExecutorClient;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import com.wise.mmruleexecutor.limits.interfaces.model.response.ProfileLimit;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class RestMmRuleExecutorClient implements InternalMmRuleExecutorClient {
    private final MmRuleExecutorClient mmRuleExecutorClient;

    public RestMmRuleExecutorClient(MmRuleExecutorClient mmRuleExecutorClient) {
        this.mmRuleExecutorClient = mmRuleExecutorClient;
    }

    @Override
    public Money getProfileLimit(Long profileId, String limitKey) {
        ProfileLimit profileLimit = mmRuleExecutorClient.getProfileLimit(profileId, LimitKey.valueOf(limitKey)).block();
        return profileLimit == null ? null : new Money(profileLimit.getLimit(), SiteCurrency.valueOf(profileLimit.getCurrency()));
    }

    @Override
    public Instant getProfileLimitExpiryTime(Long profileId, String limitKey) {
        ProfileLimit profileLimit = mmRuleExecutorClient.getProfileLimit(profileId, LimitKey.valueOf(limitKey)).block();
        return profileLimit == null ? null : profileLimit.getExpiryTime();
    }
}
