package com.transferwise.autotransfer.config.security.policy.backoffice;

import static com.transferwise.autotransfer.config.security.Roles.ROLE_SOUTHEAST_ASIA_DEV;
import static com.wise.common.security.oauth.backoffice.BackofficeUserRule.forRoles;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

public class HoldLimitExceededRemediationPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forRoles(ROLE_SOUTHEAST_ASIA_DEV);
    }
}

