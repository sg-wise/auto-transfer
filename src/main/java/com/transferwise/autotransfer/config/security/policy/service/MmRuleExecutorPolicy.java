package com.transferwise.autotransfer.config.security.policy.service;

import static com.transferwise.autotransfer.config.security.Services.MM_RULE_EXECUTOR;
import static com.wise.common.security.spiffe.ServiceRule.forService;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

public class MmRuleExecutorPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forService(MM_RULE_EXECUTOR);
    }
}
