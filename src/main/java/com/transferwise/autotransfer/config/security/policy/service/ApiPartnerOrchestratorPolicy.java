package com.transferwise.autotransfer.config.security.policy.service;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

import static com.transferwise.autotransfer.config.security.Services.API_PARTNER_ORCHESTRATOR;
import static com.wise.common.security.spiffe.ServiceRule.forService;

public class ApiPartnerOrchestratorPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forService(API_PARTNER_ORCHESTRATOR);
    }
}
