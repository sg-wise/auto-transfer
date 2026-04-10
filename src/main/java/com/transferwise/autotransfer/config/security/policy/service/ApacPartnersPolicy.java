package com.transferwise.autotransfer.config.security.policy.service;

import static com.transferwise.autotransfer.config.security.Services.APAC_PARTNERS;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;
import com.wise.common.security.spiffe.ServiceRule;

public class ApacPartnersPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return ServiceRule.forService(APAC_PARTNERS);
    }
}
