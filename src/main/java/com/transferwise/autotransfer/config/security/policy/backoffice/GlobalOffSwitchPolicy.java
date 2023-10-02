package com.transferwise.autotransfer.config.security.policy.backoffice;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;
import com.wise.common.security.oauth.backoffice.BackofficeUserRule;

public class GlobalOffSwitchPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        // internally global off switch checks different roles for different endpoints, so all we can configure is
        // that the request comes from backoffice edge and leave the role check to global off switch
        return BackofficeUserRule.forRoles();
    }
}
