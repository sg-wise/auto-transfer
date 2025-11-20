package com.transferwise.autotransfer.config.security.policy.service;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

import static com.transferwise.autotransfer.config.security.Services.PUBLIC_TRANSFER;
import static com.wise.common.security.spiffe.ServiceRule.forService;

public class PublicTransferPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forService(PUBLIC_TRANSFER);
    }
}
