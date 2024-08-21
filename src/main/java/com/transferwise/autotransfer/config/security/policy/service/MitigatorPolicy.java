package com.transferwise.autotransfer.config.security.policy.service;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

import static com.transferwise.autotransfer.config.security.Services.MITIGATOR;
import static com.transferwise.autotransfer.config.security.Services.SELF_SERVICE;
import static com.wise.common.security.spiffe.ServiceRule.forService;

public class MitigatorPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forService(MITIGATOR);
    }
}
