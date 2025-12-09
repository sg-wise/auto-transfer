package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.limits.SingaporeLimitProvider
import com.transferwise.common.domain.Country
import com.transferwise.profile.interfaces.Profile
import spock.lang.Specification
import spock.lang.Unroll

import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.mock

class SingaporeLimitProviderTest extends Specification {
    private SingaporeLimitProvider singaporeLimitProvider
    private Features featureServiceClient
    private ProfileClient profileClient

    def setup() {
        profileClient = mock(ProfileClient)
        featureServiceClient = mock(Features)
        singaporeLimitProvider = new SingaporeLimitProvider(profileClient, featureServiceClient)
    }

    def "getLimitAmount returns the correct limit when profile EXTERNAL_WP profile"() {
        given:
            def profileId = 200L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, creatorClientId: "tigerbrokers-cards"])
            doReturn(false).when(featureServiceClient).isEnabledForProfile(SingaporeLimitProvider.OPT_OUT_OF_HIGHER_LIMITS_FEATURE, 200L)
        when:
            def limitAmount = singaporeLimitProvider.getLimitAmount(profile)
            def targetBalanceAmountAfterExcessRefund = singaporeLimitProvider.getTargetBalanceAmountAfterExcessRefund(profile)
        then:
            limitAmount == BigDecimal.valueOf(5_000L) // EXTERNAL_PROFILE_LIMIT
            targetBalanceAmountAfterExcessRefund == BigDecimal.valueOf(4_950L)
    }

    def "getLimitAmount returns the full limit when feature is enabled"() {
        given:
            def profileId = 200L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, creatorClientId: "tigerbrokers-cards"])
            doReturn(true).when(featureServiceClient).isEnabledForProfile(SingaporeLimitProvider.WP_SHARED_HOLD_LIMIT_ENABLED, 200L)
        when:
            def limitAmount = singaporeLimitProvider.getLimitAmount(profile)
            def targetBalanceAmountAfterExcessRefund = singaporeLimitProvider.getTargetBalanceAmountAfterExcessRefund(profile)
        then:
            limitAmount == BigDecimal.valueOf(20_000) // FULL_LIMIT
            targetBalanceAmountAfterExcessRefund == BigDecimal.valueOf(19_950L)
    }

    @Unroll
    def "getLimitAmount returns the correct limit when profile NON_WP profile"() {
        given:
            def profileId = 200L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId])
            Profile duplicateProfile = ProfileFactory.aProfileWithProperties([id: duplicateProfileId, creatorClientId: dupliteProfileCreatorClientId, country: duplicateProfileCountry])
            doReturn(List.of(duplicateProfile)).when(profileClient).getDuplicatesForProfile(profileId)
            doReturn(false).when(featureServiceClient).isEnabledForProfile(SingaporeLimitProvider.OPT_OUT_OF_HIGHER_LIMITS_FEATURE, 200L)
        when:
            def limitAmount = singaporeLimitProvider.getLimitAmount(profile)
            def targetBalanceAmountAfterExcessRefund = singaporeLimitProvider.getTargetBalanceAmountAfterExcessRefund(profile)
        then:
            limitAmount == BigDecimal.valueOf(20_000L)
            targetBalanceAmountAfterExcessRefund == BigDecimal.valueOf(19_950L)
        where:
            duplicateProfileId | dupliteProfileCreatorClientId | duplicateProfileCountry
            200L               | "tigerbrokers-cards"          | Country.SG  // profileId is the same
            300L               | null                          | Country.SG  // not "tigerbroker"
            300L               | "tigerbrokers-cards"          | Country.US  // not Singapore country

    }

    def "getLimitAmount returns the correct limit when profile PRIMARY_WP profile"() {
        given:
            def profileId = 200L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId])
            Profile duplicateProfile = ProfileFactory.aProfileWithProperties([id: 300L, creatorClientId: "tigerbrokers-cards", country: Country.SG])
            doReturn(List.of(duplicateProfile)).when(profileClient).getDuplicatesForProfile(profileId)
            doReturn(false).when(featureServiceClient).isEnabledForProfile(SingaporeLimitProvider.OPT_OUT_OF_HIGHER_LIMITS_FEATURE, 200L)
        when:
            def limitAmount = singaporeLimitProvider.getLimitAmount(profile)
            def targetBalanceAmountAfterExcessRefund = singaporeLimitProvider.getTargetBalanceAmountAfterExcessRefund(profile)
        then:
            limitAmount == BigDecimal.valueOf(15_000L)
            targetBalanceAmountAfterExcessRefund == BigDecimal.valueOf(14_950L)
    }

    @Unroll
    def "getLimitAmount returns the correct limit when optedOutOfHigherLimit featureEnabled"() {
        given:
            def profileId = 200L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, creatorClientId: "tigerbrokers-cards"])
            Profile duplicateProfile = ProfileFactory.aProfileWithProperties([id: duplicateProfileId, creatorClientId: dupliteProfileCreatorClientId, country: duplicateProfileCountry])
            doReturn(List.of(duplicateProfile)).when(profileClient).getDuplicatesForProfile(profileId)
            doReturn(true).when(featureServiceClient).isEnabledForProfile(SingaporeLimitProvider.OPT_OUT_OF_HIGHER_LIMITS_FEATURE, 200L)
        when:
            def limitAmount = singaporeLimitProvider.getLimitAmount(profile)
            def targetBalanceAmountAfterExcessRefund = singaporeLimitProvider.getTargetBalanceAmountAfterExcessRefund(profile)
        then:
            limitAmount == BigDecimal.valueOf(5_000L)
            targetBalanceAmountAfterExcessRefund == BigDecimal.valueOf(4_950L)
        where:
            ProfileCreatorClientId | duplicateProfileId | dupliteProfileCreatorClientId | duplicateProfileCountry
            null                   | 300L               | null                          | Country.SG  // NON_WP
            null                   | 300L               | "tigerbrokers-cards"          | Country.SG  // PRIMARY_WP
            "tigerbrokers-cards"   | 300L               | null                          | Country.SG  // EXTERNAL_WP
    }

}
