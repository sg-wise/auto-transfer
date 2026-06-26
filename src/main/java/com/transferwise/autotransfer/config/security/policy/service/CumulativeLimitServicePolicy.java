package com.transferwise.autotransfer.config.security.policy.service;

import static com.transferwise.autotransfer.config.security.Services.CUMULATIVE_LIMIT_SERVICE;
import static com.wise.common.security.spiffe.ServiceRule.forService;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

public class CumulativeLimitServicePolicy implements RulePolicy {

    @Override
    public Rule getRule() {
        return forService(CUMULATIVE_LIMIT_SERVICE);
    }
}
