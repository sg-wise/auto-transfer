package com.transferwise.autotransfer.infrastructure.service.limits;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class MalaysiaLimitProvider implements LimitProvider {

    private static final BigDecimal MALAYSIA_HOLD_LIMIT_AMOUNT = BigDecimal.valueOf(20_000);
    private static final BigDecimal REMEDIATION_TRIGGER_AMOUNT = BigDecimal.valueOf(20_001);
    private static final BigDecimal TARGET_BALANCE_AFTER_EXCESS_REFUND = BigDecimal.valueOf(19_900);

    private static final BigDecimal INCREASED_MALAYSIA_HOLD_LIMIT_AMOUNT = BigDecimal.valueOf(50_000);
    private static final BigDecimal INCREASED_REMEDIATION_TRIGGER_AMOUNT = BigDecimal.valueOf(50_001);
    private static final BigDecimal INCREASED_TARGET_BALANCE_AFTER_EXCESS_REFUND = BigDecimal.valueOf(49_900);

    private static final BigDecimal LOWERED_MALAYSIA_HOLD_LIMIT_AMOUNT = BigDecimal.valueOf(100);
    private static final SiteCurrency CURRENT_MALAYSIA_HOLD_LIMIT_CURRENCY = SiteCurrency.MYR;

    private static final String LOWERED_MALAYSIA_HOLD_LIMIT_FOR_INTERNAL_TESTING_FEATURE_FLAG = "lowered_malaysia_hold_limit_for_internal_testing";
    private static final String MALAYSIA_HOLD_LIMIT_50K_FEATURE_FLAG = "malaysia_hold_limit_50k";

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
        if (hasLoweredLimit(profile)) {
            return LOWERED_MALAYSIA_HOLD_LIMIT_AMOUNT;
        }
        return hasIncreasedLimit(profile) ? INCREASED_MALAYSIA_HOLD_LIMIT_AMOUNT : MALAYSIA_HOLD_LIMIT_AMOUNT;
    }

    @Override
    public BigDecimal getRemediationTriggerAmount(Profile profile) {
        if (hasLoweredLimit(profile)) {
            return LOWERED_MALAYSIA_HOLD_LIMIT_AMOUNT;
        }
        return hasIncreasedLimit(profile) ? INCREASED_REMEDIATION_TRIGGER_AMOUNT : REMEDIATION_TRIGGER_AMOUNT;
    }

    @Override
    public BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) {
        return hasIncreasedLimit(profile) ? INCREASED_TARGET_BALANCE_AFTER_EXCESS_REFUND : TARGET_BALANCE_AFTER_EXCESS_REFUND;
    }

    private boolean hasLoweredLimit(Profile profile) {
        return features.isEnabledForProfile(LOWERED_MALAYSIA_HOLD_LIMIT_FOR_INTERNAL_TESTING_FEATURE_FLAG, profile.getId());
    }

    private boolean hasIncreasedLimit(Profile profile) {
        return features.assignForProfile(MALAYSIA_HOLD_LIMIT_50K_FEATURE_FLAG, profile.getId());
    }
}
