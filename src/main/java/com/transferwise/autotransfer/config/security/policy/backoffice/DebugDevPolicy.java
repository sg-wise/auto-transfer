package com.transferwise.autotransfer.config.security.policy.backoffice;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;
import com.wise.common.security.core.OrRule;
import com.wise.common.security.oauth.backoffice.BackofficeUserRule;

import static com.transferwise.autotransfer.config.security.Roles.ROLE_SOUTH_ASIA_DEV;
import static com.transferwise.autotransfer.config.security.Roles.ROLE_SOUTHEAST_ASIA_DEV;

public class DebugDevPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return OrRule.anyOf(
            BackofficeUserRule.forRoles(ROLE_SOUTH_ASIA_DEV),
            BackofficeUserRule.forRoles(ROLE_SOUTHEAST_ASIA_DEV)
        );
    }
}
