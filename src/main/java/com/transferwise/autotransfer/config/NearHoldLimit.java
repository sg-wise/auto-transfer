package com.transferwise.autotransfer.config;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.MoneyHeldLimit;
import com.transferwise.profile.interfaces.Profile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class NearHoldLimit {

    private static final String EXCLUDE_SG_DIVESTED_PROFILES = "exclude-sg-divested-profiles";

    @Qualifier("cached")
    private final ProfileClient profileClient;
    private final GetMoneyHeld getMoneyHeld;
    private final GetExcessMoneyRefundRule getExcessMoneyRefundRule;
    private final Features features;

    public boolean isProfileNearHoldLimit(Long profileId) {
        try {
            Profile profile = profileClient.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            Optional<ExcessMoneyRefundRule> nearLimitRefundRule = getApplicableNearLimitRefundRule(profile);
            if (nearLimitRefundRule.isEmpty()) {
                log.info("No near hold limit refund rule found for profile {}", profileId);
                return false;
            }
            if (features.isEnabledForProfile(EXCLUDE_SG_DIVESTED_PROFILES, profileId)) {
                log.info("Profile is excluded from near hold limit processing {}", profileId);
                return false;
            }

            Optional<MoneyHeldLimit> maybeMoneyHoldLimit = getMoneyHeld.getMoneyHeld(profile, true);
            return isProfileNearHoldLimit(maybeMoneyHoldLimit, nearLimitRefundRule);
        } catch (Exception ex) {
            log.error("Unable to check if profile {} is near hold limit: {}", profileId, ex.getMessage(), ex);
            return false;
        }
    }

    public Optional<ExcessMoneyRefundRule> getApplicableNearLimitRefundRule(Profile profile) {
        return getExcessMoneyRefundRule.getApplicableRule(profile).filter(it ->
            it.getNearHoldLimitNotificationConfig() != null
        );
    }

    public boolean isProfileNearHoldLimit(Optional<MoneyHeldLimit> maybeMoneyHeldLimit, Optional<ExcessMoneyRefundRule> maybeNearLimitRefundRule) {
        if (maybeMoneyHeldLimit.isEmpty()
            || maybeNearLimitRefundRule.isEmpty()
            || maybeMoneyHeldLimit.get().moneyHeldInCash().isEmpty()) {
            log.error("Money held limit or near limit money refund rule or money held is empty");
            return false;
        }

        ExcessMoneyRefundRule nearLimitRefundRule = maybeNearLimitRefundRule.get();

        if (nearLimitRefundRule.getNearHoldLimitNotificationConfig() == null) {
            log.info("Near hold limit notification config is null");
            return false;
        }
        BigDecimal moneyHeldValue = maybeMoneyHeldLimit.get().moneyHeldInCash().get().getValue();
        BigDecimal limitValue = maybeMoneyHeldLimit.get().limitAmount().getValue();
        BigDecimal nearLimitValue = limitValue.multiply(nearLimitRefundRule.getNearHoldLimitNotificationConfig().getNearLimitThresholdFactor());

        return moneyHeldValue.compareTo(nearLimitValue) >= 0 && moneyHeldValue.compareTo(limitValue) < 0;
    }
}
