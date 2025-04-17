package com.transferwise.autotransfer.client.mmruleexecutor;

import com.transferwise.autotransfer.model.Money;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.mmruleexecutor.client.MmRuleExecutorClient;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import com.wise.mmruleexecutor.limits.interfaces.model.ProfileLimitQuery;
import com.wise.mmruleexecutor.limits.interfaces.model.response.ProfileLimit;
import org.springframework.stereotype.Component;

@Component
public class RestMmRuleExecutorClient implements InternalMmRuleExecutorClient {
    private final MmRuleExecutorClient mmRuleExecutorClient;

    public RestMmRuleExecutorClient(MmRuleExecutorClient mmRuleExecutorClient) {
        this.mmRuleExecutorClient = mmRuleExecutorClient;
    }

    @Override
    public Money getProfileLimit(Long profileId, String limitKey) {
        ProfileLimitQuery query = ProfileLimitQuery
            .builder()
            .profileId(profileId)
            .limitKey(LimitKey.valueOf(limitKey))
            .build();
        ProfileLimit profileLimit = mmRuleExecutorClient.getProfileLimit(query).block();
        return profileLimit == null ? null : new Money(profileLimit.getLimit(), SiteCurrency.valueOf(profileLimit.getCurrency()));
    }
}
