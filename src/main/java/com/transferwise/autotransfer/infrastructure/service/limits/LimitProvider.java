package com.transferwise.autotransfer.infrastructure.service.limits;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;

import java.math.BigDecimal;

public interface LimitProvider {
    SiteCurrency getLimitCurrency();

    BigDecimal getLimitAmount(Profile profile);

    BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile);

    default BigDecimal getRemediationTriggerAmount(Profile profile) {
        return getLimitAmount(profile);
    }

    default boolean shouldAggregateRelatedProfiles(Profile profile) {
        return false;
    }
}
