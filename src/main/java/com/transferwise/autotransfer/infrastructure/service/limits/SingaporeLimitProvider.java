package com.transferwise.autotransfer.infrastructure.service.limits;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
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
public class SingaporeLimitProvider implements LimitProvider {
    public static final String OPT_OUT_OF_HIGHER_LIMITS_FEATURE = "OPT_OUT_OF_HIGHER_LIMITS_FEATURE";
    public static final String WP_SHARED_HOLD_LIMIT_ENABLED = "WP_SHARED_HOLD_LIMIT_ENABLED";
    private static final String TIGER_BROKERS_CLIENT_ID = "tigerbrokers-cards";
    private static final BigDecimal OLD_LIMIT = BigDecimal.valueOf(5000L);
    // Limit for duplicate profile from connected partner
    private static final BigDecimal EXTERNAL_WP_LIMIT = BigDecimal.valueOf(5000L);
    // Limit for primary Wise profile with duplicate profile
    private static final BigDecimal PRIMARY_WP_LIMIT = BigDecimal.valueOf(15_000L);
    private static final BigDecimal NON_WP_LIMIT = BigDecimal.valueOf(20_000L);
    private static final BigDecimal FULL_LIMIT = BigDecimal.valueOf(20_000L);
    // Limit buffer of $50 is added to prevent rate fluctuations from transferring small excess amounts
    private static final BigDecimal LIMIT_BUFFER = BigDecimal.valueOf(50L);

    private final ProfileClient profileClient;

    private final Features features;

    private enum SharedProfileType {
        // Main Wise profile with profile duplicate
        PRIMARY_WP,
        // Profile duplicate from connected partner
        EXTERNAL_WP,
        // No profile duplicate
        NON_WP
    }

    public SingaporeLimitProvider(@Qualifier("cached") ProfileClient profileClient, Features features) {
        this.profileClient = profileClient;
        this.features = features;
    }

    @Override
    public SiteCurrency getLimitCurrency() {
        return SiteCurrency.SGD;
    }

    @Override
    public BigDecimal getLimitAmount(Profile profile) {

        if (features.isEnabledForProfile(OPT_OUT_OF_HIGHER_LIMITS_FEATURE, profile.getId())) {
            return OLD_LIMIT;
        }

        if (features.isEnabledForProfile(WP_SHARED_HOLD_LIMIT_ENABLED, profile.getId())) {
            log.info("Feature {} for profile {} is enabled, applying full limit {}", WP_SHARED_HOLD_LIMIT_ENABLED, profile.getId(), FULL_LIMIT);
            return FULL_LIMIT;
        }

        SharedProfileType profileType = profileOrSharedProfilesBelongToWisePlatform(profile);
        BigDecimal limit = switch (profileType) {
            case PRIMARY_WP -> PRIMARY_WP_LIMIT;
            case EXTERNAL_WP -> EXTERNAL_WP_LIMIT;
            case NON_WP -> NON_WP_LIMIT;
        };

        log.info("Limit amount for profile {} with creator {} determined to be {}", profile.getId(), profile.getCreatorClientId(), limit);
        return limit;
    }

    @Override
    public BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) {
        return getLimitAmount(profile).subtract(LIMIT_BUFFER);
    }

    @Override
    public boolean shouldAggregateRelatedProfiles(Profile profile) {
        boolean isEnabled = features.isEnabledForProfile(WP_SHARED_HOLD_LIMIT_ENABLED, profile.getId());
        if (isEnabled) {
            log.info("Feature {} for profile {} is enabled", WP_SHARED_HOLD_LIMIT_ENABLED, profile.getId());
        }
        return isEnabled;
    }

    private SharedProfileType profileOrSharedProfilesBelongToWisePlatform(Profile profile) {
        if (Objects.equals(profile.getCreatorClientId(), TIGER_BROKERS_CLIENT_ID)) {
            return SharedProfileType.EXTERNAL_WP;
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
            return SharedProfileType.PRIMARY_WP;
        }
        return SharedProfileType.NON_WP;
    }
}
