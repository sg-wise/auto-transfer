package com.transferwise.autotransfer.config.security.policy.service;

import static com.transferwise.autotransfer.config.security.Services.NOTIFICATION_SERVICE;
import static com.wise.common.security.spiffe.ServiceRule.forService;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

public class NotificationServicePolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forService(NOTIFICATION_SERVICE);
    }
}
