package com.transferwise.autotransfer.infrastructure.service.jpydefaultholdinglimitnotif;

import com.transferwise.autotransfer.infrastructure.service.common.BalanceService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule;
import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity;
import com.transferwise.autotransfer.persistence.repository.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivityRepository;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

import static com.transferwise.autotransfer.infrastructure.service.limits.JapanLimitProvider.DEFAULT_JPY_HOLDING_LIMIT;

@Slf4j
@Component
public class ShouldStopJpyLimitTrackingActivity {
    private final ProfileService profileService;
    private final GetExcessMoneyRefundRule getExcessMoneyRefundRule;
    private final JpyDefaultHoldingLimitTrackingActivityRepository jpyDefaultHoldingLimitTrackingActivityRepository;
    private final BalanceService balanceService;

    public ShouldStopJpyLimitTrackingActivity(ProfileService profileService, GetExcessMoneyRefundRule getExcessMoneyRefundRule, BalanceService balanceService, JpyDefaultHoldingLimitTrackingActivityRepository jpyDefaultHoldingLimitTrackingActivityRepository) {
        this.profileService = profileService;
        this.getExcessMoneyRefundRule = getExcessMoneyRefundRule;
        this.balanceService = balanceService;
        this.jpyDefaultHoldingLimitTrackingActivityRepository = jpyDefaultHoldingLimitTrackingActivityRepository;
    }

    public boolean execute(Long profileId) {
        Profile profile = profileService.getProfileById(profileId);
        if (profile == null) {
            log.info("[ShouldStopJpyLimitTrackingActivity] NOT STOPPING - profile: {} cannot be found", profileId);
            return false;
        }
        // Profile must be JP customer for us to continue with the check
        boolean isProfileSubjectedToJpyLimit = getExcessMoneyRefundRule.hasApplicableRule(profile, Country.JP);
        if (!isProfileSubjectedToJpyLimit) {
            log.info("[ShouldStopJpyLimitTrackingActivity] NOT STOPPING - profile: {} is not subjected to JPY limit", profileId);
            return false;
        }

        Optional<JpyDefaultHoldingLimitTrackingActivity> maybeActivity = Optional.ofNullable(
            jpyDefaultHoldingLimitTrackingActivityRepository.findLatestNotStoppedActivity(profileId)
        );
        if (maybeActivity.isEmpty()) {
            log.info("[ShouldStopJpyLimitTrackingActivity] NOT STOPPING - profile: {} does not have an active activity", profileId);
            return false;
        }

        Optional<MoneyValue> maybeHoldingAmount = balanceService.getTotalCashBalanceValue(profileId, SiteCurrency.JPY);
        if (maybeHoldingAmount.isPresent() && maybeHoldingAmount.get().getValue().compareTo(DEFAULT_JPY_HOLDING_LIMIT) > 0) {
            log.info("[ShouldStopJpyLimitTrackingActivity] NOT STOPPING - profile: {} is holding more than default holding amount", profileId);
            return false;
        }

        return true;
    }
}
