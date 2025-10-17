package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.fx.payment.SiteCurrency;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class HoldLimitExcessMoneyEligibilityService {

    private static final String EXCLUDE_SG_DIVESTED_PROFILES = "exclude-sg-divested-profiles";

    private final GetExcessMoney getExcessMoney;
    private final Features features;

    public boolean isDepositEligibleForExcessMoneyCheck(Long profileId, SiteCurrency depositCurrency) {
        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId, depositCurrency);

        boolean triggeredNonMyrRule = excessMoney.isPresent() && excessMoney.get().getTriggeredRule().getLimitCurrency() != SiteCurrency.MYR;

        if (!triggeredNonMyrRule) {
            return false;
        }

        boolean isFeatureEnabled = features.isEnabledForProfile(EXCLUDE_SG_DIVESTED_PROFILES, profileId);
        if (isFeatureEnabled) {
            log.info("Profile {} excluded from excess money check due to feature flag {}", profileId, EXCLUDE_SG_DIVESTED_PROFILES);
            return false;
        }
        return true;
    }

    public boolean isDepositEligibleForHoldLimitRemediation(Long profileId, SiteCurrency depositCurrency) {
        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId, depositCurrency);
        return excessMoney.isPresent() && excessMoney.get().getTriggeredRule().getLimitCurrency() == SiteCurrency.MYR;
    }
}
