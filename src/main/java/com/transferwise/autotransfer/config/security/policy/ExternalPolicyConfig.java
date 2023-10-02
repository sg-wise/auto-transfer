package com.transferwise.autotransfer.config.security.policy;

import com.transferwise.autotransfer.config.security.policy.backoffice.GlobalOffSwitchPolicy;
import com.transferwise.autotransfer.config.security.policy.backoffice.SystemOptionPolicy;
import com.transferwise.common.systemoption.api.SystemOptionController;
import com.transferwise.switchoff.controller.SwitchOffController;
import com.wise.common.security.core.WiseSecurityConfig;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ExternalPolicyConfig {
    public ExternalPolicyConfig(WiseSecurityConfig config) {
        config.registerPolicyForClass(SystemOptionController.class, SystemOptionPolicy.class);
        config.registerPolicyForClass(SwitchOffController.class, GlobalOffSwitchPolicy.class);
    }
}
