package com.transferwise.autotransfer.config.security.policy.backoffice;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

import static com.transferwise.autotransfer.config.security.Roles.ROLE_SOUTHEAST_ASIA_DEV;
import static com.wise.common.security.oauth.backoffice.BackofficeUserRule.forRoles;

public class SouthEastAsiaDevPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forRoles(ROLE_SOUTHEAST_ASIA_DEV);
    }
}
