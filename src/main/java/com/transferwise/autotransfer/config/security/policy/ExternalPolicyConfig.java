package com.transferwise.autotransfer.config.security.policy;

import com.transferwise.autotransfer.config.security.policy.backoffice.DebugDevPolicy;
import com.transferwise.autotransfer.config.security.policy.backoffice.GlobalOffSwitchPolicy;
import com.transferwise.autotransfer.config.security.policy.backoffice.SystemOptionPolicy;
import com.transferwise.common.systemoption.api.SystemOptionController;
import com.transferwise.switchoff.controller.SwitchOffController;
import com.transferwise.switchoff.controller.TeamController;
import com.wise.common.security.core.WiseSecurityConfig;
import org.springdoc.webmvc.api.OpenApiWebMvcResource;
import org.springdoc.webmvc.ui.SwaggerConfigResource;
import org.springdoc.webmvc.ui.SwaggerWelcomeWebMvc;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ExternalPolicyConfig {

    public ExternalPolicyConfig(WiseSecurityConfig config) {
        config.registerPolicyForClass(SystemOptionController.class, SystemOptionPolicy.class);
        config.registerPolicyForClass(SwitchOffController.class, GlobalOffSwitchPolicy.class);
        config.registerPolicyForClass(SwaggerWelcomeWebMvc.class, DebugDevPolicy.class);
        config.registerPolicyForClass(SwaggerConfigResource.class, DebugDevPolicy.class);
        config.registerPolicyForClass(OpenApiWebMvcResource.class, DebugDevPolicy.class);
        config.registerPolicyForClass(TeamController.class, GlobalOffSwitchPolicy.class);
    }
}
