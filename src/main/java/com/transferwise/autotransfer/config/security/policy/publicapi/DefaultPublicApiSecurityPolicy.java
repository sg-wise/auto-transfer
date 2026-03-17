package com.transferwise.autotransfer.config.security.policy.publicapi;

import com.wise.common.security.Rule;
import com.wise.common.security.RulePolicy;
import com.wise.common.security.publicapi.policy.DefaultPublicApiPolicy;

public class DefaultPublicApiSecurityPolicy implements RulePolicy {
    // Read more about how to write policies here:
    // https://dev.tw.ee/catalog/default/component/wise-security/docs/securing-your-endpoints/
    @Override
    public Rule getRule() {
        return new DefaultPublicApiPolicy().getRule();
    }
}
