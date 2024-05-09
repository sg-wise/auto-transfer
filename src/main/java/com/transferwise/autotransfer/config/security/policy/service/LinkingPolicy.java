package com.transferwise.autotransfer.config.security.policy.service;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

import static com.transferwise.autotransfer.config.security.Services.LINKING;
import static com.wise.common.security.spiffe.ServiceRule.forService;

public class LinkingPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forService(LINKING);
    }
}
