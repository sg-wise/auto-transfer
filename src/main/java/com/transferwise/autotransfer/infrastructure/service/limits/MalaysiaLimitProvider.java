package com.transferwise.autotransfer.infrastructure.service.limits;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class MalaysiaLimitProvider implements LimitProvider {

    private static final BigDecimal CURRENT_MALAYSIA_HOLD_LIMIT_AMOUNT = BigDecimal.valueOf(20_000);
    private static final BigDecimal REMEDIATION_TRIGGER_AMOUNT = BigDecimal.valueOf(20_001);
    private static final BigDecimal LOWERED_MALAYSIA_HOLD_LIMIT_AMOUNT = BigDecimal.valueOf(100);
    private static final SiteCurrency CURRENT_MALAYSIA_HOLD_LIMIT_CURRENCY = SiteCurrency.MYR;
    private static final BigDecimal TARGET_BALANCE_AFTER_EXCESS_REFUND = BigDecimal.valueOf(19_900);

    private static final String LOWERED_MALAYSIA_HOLD_LIMIT_FOR_INTERNAL_TESTING_FEATURE_FLAG = "lowered_malaysia_hold_limit_for_internal_testing";

    private final Features features;

    public MalaysiaLimitProvider(Features features) {
        this.features = features;
    }

    @Override
    public SiteCurrency getLimitCurrency() {
        return CURRENT_MALAYSIA_HOLD_LIMIT_CURRENCY;
    }

    @Override
    public BigDecimal getLimitAmount(Profile profile) {
        boolean doesProfileHaveLoweredLimit = features.isEnabledForProfile(LOWERED_MALAYSIA_HOLD_LIMIT_FOR_INTERNAL_TESTING_FEATURE_FLAG, profile.getId());
        return doesProfileHaveLoweredLimit ? LOWERED_MALAYSIA_HOLD_LIMIT_AMOUNT : CURRENT_MALAYSIA_HOLD_LIMIT_AMOUNT;
    }

    @Override
    public BigDecimal getRemediationTriggerAmount(Profile profile) {
        boolean doesProfileHaveLoweredLimit = features.isEnabledForProfile(LOWERED_MALAYSIA_HOLD_LIMIT_FOR_INTERNAL_TESTING_FEATURE_FLAG, profile.getId());
        return doesProfileHaveLoweredLimit ? LOWERED_MALAYSIA_HOLD_LIMIT_AMOUNT : REMEDIATION_TRIGGER_AMOUNT;
    }

    @Override
    public BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) {
        return TARGET_BALANCE_AFTER_EXCESS_REFUND;
    }
}
