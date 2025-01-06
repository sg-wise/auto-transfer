package com.transferwise.autotransfer.infrastructure.service.excessmoney;

import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;

import java.util.Collection;
import java.util.Optional;
import java.util.function.Predicate;

@Slf4j
public class GetExcessMoneyRefundRule {
    private final FeatureServiceClient featureServiceClient;
    private final Collection<ExcessMoneyRefundRule> excessMoneyConfigs;

    public GetExcessMoneyRefundRule(FeatureServiceClient featureServiceClient, Collection<ExcessMoneyRefundRule> excessMoneyConfigs) {
        this.featureServiceClient = featureServiceClient;
        this.excessMoneyConfigs = excessMoneyConfigs;
    }

    public boolean hasApplicableRule(Profile profile, Country country) {
        return excessMoneyConfigs.stream()
            .filter(c -> c.getProfileCountry() == country)
            .anyMatch(isApplicableForProfile(profile));
    }

    public Optional<ExcessMoneyRefundRule> getApplicableRule(Profile profile) {
        return excessMoneyConfigs.stream()
            .filter(isApplicableForProfile(profile))
            .findFirst();
    }

    private Predicate<ExcessMoneyRefundRule> isApplicableForProfile(Profile profile) {
        return config ->
            profile.getAddress() != null
                && config.getProfileCountry().countryISO3code().equalsIgnoreCase(profile.getAddress().getCountryIso3Code())
                && config.getProfileTypes().contains(profile.getType())
                && isApplicableBasedOnFeatureLock(config, profile.getId());
    }

    private boolean isApplicableBasedOnFeatureLock(ExcessMoneyRefundRule refundRule, Long profileId) {
        if (refundRule.getExcludeProfilesWithFeature().isPresent() && isFeatureEnabledForProfile(refundRule.getExcludeProfilesWithFeature().get(), profileId)) {
            return false;
        }

        if (refundRule.getIncludeProfilesWithFeature().isPresent()) {
            return isFeatureEnabledForProfile(refundRule.getIncludeProfilesWithFeature().get(), profileId);
        }

        return true;
    }

    private boolean isFeatureEnabledForProfile(String featureName, Long profileId) {
        try {
            return featureServiceClient.isEnabledForProfile(featureName, profileId);
        } catch (Exception ex) {
            log.error("Error getting feature assignment for feature={} and profile={}. Returning not assigned.", featureName, profileId, ex);
            return false;
        }
    }
}
