package com.transferwise.autotransfer.infrastructure.service.jpydefaultholdinglimitnotif;

import com.transferwise.autotransfer.client.mmruleexecutor.InternalMmRuleExecutorClient;
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.Money;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

import static com.transferwise.autotransfer.infrastructure.service.limits.JapanLimitProvider.DEFAULT_JPY_HOLDING_LIMIT;

@Slf4j
@Component
public class ShouldStartJpyLimitTrackingActivity {
    private final ProfileService profileService;
    private final GetExcessMoneyRefundRule getExcessMoneyRefundRule;
    private final InternalMmRuleExecutorClient internalMmRuleExecutorClient;
    private final BalanceService balanceService;

    public ShouldStartJpyLimitTrackingActivity(ProfileService profileService, GetExcessMoneyRefundRule getExcessMoneyRefundRule, InternalMmRuleExecutorClient internalMmRuleExecutorClient, BalanceService balanceService) {
        this.profileService = profileService;
        this.getExcessMoneyRefundRule = getExcessMoneyRefundRule;
        this.internalMmRuleExecutorClient = internalMmRuleExecutorClient;
        this.balanceService = balanceService;
    }

    public boolean execute(Long profileId) {
        Profile profile = profileService.getProfileById(profileId);
        if (profile == null) {
            log.info("[ShouldStartJpyLimitTrackingActivity] NOT STARTING - profile: {} cannot be found", profileId);
            return false;
        }
        // Profile must be JP customer for us to continue with the check
        boolean isProfileSubjectedToJpyLimit = getExcessMoneyRefundRule.hasApplicableRule(profile, Country.JP);
        if (!isProfileSubjectedToJpyLimit) {
            log.info("[ShouldStartJpyLimitTrackingActivity] NOT STARTING - profile: {} is not subjected to JPY limit", profileId);
            return false;
        }

        // If profile is currently using the default limit, we don't need to track the activity
        // Note: This is a hacky solution to find out if the current limit is the default limit - taking this option as it's the fastest

        Money currentHoldingLimitForJpy = internalMmRuleExecutorClient.getProfileLimit(profileId, LimitKey.HOLD_JPY_LIMITS.name());
        if (currentHoldingLimitForJpy == null) {
            log.info("[ShouldStartJpyLimitTrackingActivity] NOT STARTING - profile: {} has no JPY holding limit", profileId);
            return false;
        }

        boolean isCurrentLimitTheDefaultLimit = DEFAULT_JPY_HOLDING_LIMIT.compareTo(currentHoldingLimitForJpy.amount()) == 0;
        if (isCurrentLimitTheDefaultLimit) {
            log.info("[ShouldStartJpyLimitTrackingActivity] NOT STARTING - profile: {} has default JPY holding limit", profileId);
            return false;
        }

        Optional<MoneyValue> maybeHoldingAmount = balanceService.getTotalCashBalanceValue(profileId, currentHoldingLimitForJpy.currency());
        if (maybeHoldingAmount.isEmpty()) {
            log.info("[ShouldStartJpyLimitTrackingActivity] NOT STARTING - profile: {} has no JPY holding amount", profileId);
            return false;
        }

        if (maybeHoldingAmount.get().getValue().compareTo(DEFAULT_JPY_HOLDING_LIMIT) <= 0) {
            log.info("[ShouldStartJpyLimitTrackingActivity] NOT STARTING - profile: {} is holding less than default holding amount", profileId);
            return false;
        }

        return true;
    }
}
