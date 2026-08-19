package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.util.ExcessMoneyUtil;
import com.transferwise.fx.payment.SiteCurrency;

import java.util.Optional;

import com.transferwise.profile.interfaces.Profile;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class HoldLimitExcessMoneyEligibilityService {

    private final GetExcessMoney getExcessMoney;
    private final Features features;

    public boolean isDepositEligibleForExcessMoneyCheck(Long profileId, SiteCurrency depositCurrency) {
        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId, depositCurrency);
        return excessMoney.isPresent()
            && excessMoney.get().getTriggeredRule().getLimitCurrency() != SiteCurrency.MYR
            && !isSgHoldLimitRemediationEnabled(excessMoney.get().getProfile(), excessMoney.get().getTriggeredRule().getLimitCurrency());
    }

    public boolean isDepositEligibleForHoldLimitRemediation(Long profileId, SiteCurrency depositCurrency) {
        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId, depositCurrency);
        return excessMoney.isPresent()
            && (excessMoney.get().getTriggeredRule().getLimitCurrency() == SiteCurrency.MYR
                || isSgHoldLimitRemediationEnabled(excessMoney.get().getProfile(), excessMoney.get().getTriggeredRule().getLimitCurrency()))
            && excessMoney.get().exceedsRemediationThreshold();
    }

    private boolean isSgHoldLimitRemediationEnabled(Profile profile, SiteCurrency limitCurrency) {
        if (SiteCurrency.SGD != limitCurrency) {
            return false;
        }
        return ExcessMoneyUtil.isProfileEnabledForSgHoldLimitRemediation(profile, features);
    }
}
