package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Slf4j
@Component
public class SingaporeDynamicLimitAmountProvider implements DynamicLimitAmountProvider {

    public static final String INCREASE_LIMITS_FEATURE = "SINGAPORE_INCREASE_LIMITS";
    private static final String TIGER_BROKERS_CLIENT_ID = "tigerbrokers-cards";
    private static final BigDecimal LIMIT = BigDecimal.valueOf(5000L);
    private static final BigDecimal INCREASED_LIMIT = BigDecimal.valueOf(20_000L);

    private final ProfileClient profileClient;

    private final FeatureServiceClient featureServiceClient;

    public SingaporeDynamicLimitAmountProvider(@Qualifier("cached") ProfileClient profileClient, FeatureServiceClient featureServiceClient) {
        this.profileClient = profileClient;
        this.featureServiceClient = featureServiceClient;
    }

    @Override
    public BigDecimal getLimitAmount(Profile profile) {
        if (profileOrSharedProfilesBelongToWisePlatform(profile)) {
            log.info("Limit amount for profile {} with creator {} determined to be {}", profile.getId(), profile.getCreatorClientId(), LIMIT);
            return LIMIT;
        }

        if (featureServiceClient.assignForProfile(INCREASE_LIMITS_FEATURE, profile.getId())) {
            log.info("Limit amount for profile {} determined to be {} - feature enabled", profile.getId(), INCREASED_LIMIT);
            return INCREASED_LIMIT;
        }
        log.info("Limit amount for profile {} determined to be {} - feature disabled", profile.getId(), LIMIT);
        return LIMIT;
    }

    @Override
    public BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) {
        return getLimitAmount(profile);
    }

    private boolean profileOrSharedProfilesBelongToWisePlatform(Profile profile) {
        if (Objects.equals(profile.getCreatorClientId(), TIGER_BROKERS_CLIENT_ID)) {
            return true;
        }

        List<Profile> identifiedDuplicateWisePlatformProfiles = profileClient.getDuplicatesForProfile(profile.getId())
            .stream()
            .filter(it -> !Objects.equals(it.getId(), profile.getId()))
            .filter(it -> it.getType() == ProfileType.PERSONAL)
            .filter(it -> it.getAddress() != null && Objects.equals(it.getAddress().getCountryIso3Code(), Country.SG.countryISO3code()))
            .filter(it -> Objects.equals(it.getCreatorClientId(), TIGER_BROKERS_CLIENT_ID))
            .toList();
        if (!identifiedDuplicateWisePlatformProfiles.isEmpty()) {
            log.info("Duplicate tiger broker profiles for {} are {}",
                profile.getId(),
                identifiedDuplicateWisePlatformProfiles.stream()
                    .map(Profile::getId)
                    .map(String::valueOf)
                    .collect(Collectors.joining(", "))
            );
            return true;
        }
        return false;
    }
}
