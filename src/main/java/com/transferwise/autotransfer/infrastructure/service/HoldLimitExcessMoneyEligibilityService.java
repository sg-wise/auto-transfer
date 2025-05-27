package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.ProfileUpdatedEvent;
import java.util.List;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class HoldLimitExcessMoneyEligibilityService {

    private static final String MYR_HOLD_LIMIT_REMEDIATION_ROLLOUT_ENABLED = "myr-hold-limit-remediation-rollout-enabled";

    private final GetExcessMoney getExcessMoney;
    private final Features features;

    public boolean isDepositEligibleForExcessMoneyCheck(Long profileId, SiteCurrency depositCurrency) {
        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId, depositCurrency);
        return excessMoney.stream().anyMatch(money -> !isMyrHoldLimitRolledOutToCustomer(profileId, money));
    }

    public boolean isDepositEligibleForHoldLimitRemediation(Long profileId, SiteCurrency depositCurrency) {
        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId, depositCurrency);
        return excessMoney.stream().anyMatch(money -> isMyrHoldLimitRolledOutToCustomer(profileId, money));
    }

    private boolean isMyrHoldLimitRolledOutToCustomer(Long profileId, ExcessMoney excessMoney) {
        boolean isMyrHoldLimit = excessMoney.getTriggeredRule().getLimitCurrency() == SiteCurrency.MYR;
        boolean isMyrHoldLimitRemediationFeatureAssigned = features.assignForProfile(MYR_HOLD_LIMIT_REMEDIATION_ROLLOUT_ENABLED, profileId);
        return isMyrHoldLimit && isMyrHoldLimitRemediationFeatureAssigned;
    }

}
