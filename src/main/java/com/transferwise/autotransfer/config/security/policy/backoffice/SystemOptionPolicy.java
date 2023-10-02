package com.transferwise.autotransfer.config.security.policy.backoffice;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

import static com.transferwise.autotransfer.config.security.Roles.ROLE_EDIT_SYSTEM_OPTIONS;
import static com.wise.common.security.oauth.backoffice.BackofficeUserRule.forRoles;

public class SystemOptionPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forRoles(ROLE_EDIT_SYSTEM_OPTIONS);
    }
}
