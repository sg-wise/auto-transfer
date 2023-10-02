package com.transferwise.autotransfer.config.security.policy.backoffice;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;

import static com.transferwise.autotransfer.config.security.Roles.ROLE_TRANSFER_DEPOSIT_ISSUE_EDIT;
import static com.wise.common.security.oauth.backoffice.BackofficeUserRule.forRoles;

public class TransferDepositIssueEditPolicy implements RulePolicy {
    @Override
    public Rule getRule() {
        return forRoles(ROLE_TRANSFER_DEPOSIT_ISSUE_EDIT);
    }
}
