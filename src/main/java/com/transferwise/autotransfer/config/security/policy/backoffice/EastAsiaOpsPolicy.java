package com.transferwise.autotransfer.config.security.policy.backoffice;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;
import com.wise.common.security.RulePreparationError;

import static com.transferwise.autotransfer.config.security.Roles.ROLE_TEAM_EAST_ASIA;
import static com.wise.common.security.oauth.backoffice.BackofficeUserRule.forRoles;

public class EastAsiaOpsPolicy implements RulePolicy {
    @Override
    public Rule getRule() throws RulePreparationError {
        return forRoles(ROLE_TEAM_EAST_ASIA);
    }
}
