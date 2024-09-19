package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.common.domain.Country
import com.transferwise.profile.interfaces.Profile
import spock.lang.Unroll
import static org.mockito.Mockito.doReturn

class SingaporeDynamicLimitAmountProviderTest extends BaseIntegrationSpec {

    @Unroll
    def "getLimitAmount returns the correct limit when profile EXTERNAL_WP profile"() {
        given:
            def profileId = 200L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, creatorClientId: "tigerbrokers-cards"])
            doReturn(featureEnabled).when(featureServiceClient).assignForUser("SPLIT_LIMITS_FEATURE", 10L)
            doReturn(false).when(featureServiceClient).isEnabledForProfile(SingaporeDynamicLimitAmountProvider.OPT_OUT_OF_HIGHER_LIMITS_FEATURE, 200L)
        when:
            def limitAmount = singaporeDynamicLimitAmountProvider.getLimitAmount(profile)
        then:
            limitAmount == actualLimitAmount
        where:
            featureEnabled || actualLimitAmount
            true           || BigDecimal.valueOf(5000L) // EXTERNAL_PROFILE_LIMIT
            false          || BigDecimal.valueOf(5000L) // OLD_LIMIT

    }

    @Unroll
    def "getLimitAmount returns the correct limit when profile NON_WP profile"() {
        given:
            def profileId = 200L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId])
            Profile duplicateProfile = ProfileFactory.aProfileWithProperties([id: duplicateProfileId, creatorClientId: dupliteProfileCreatorClientId, country: duplicateProfileCountry])
            doReturn(List.of(duplicateProfile)).when(profileClient).getDuplicatesForProfile(profileId)
            doReturn(featureEnabled).when(featureServiceClient).assignForUser("SPLIT_LIMITS_FEATURE", 10L) // feature is not relevant to NON_WP
            doReturn(false).when(featureServiceClient).isEnabledForProfile(SingaporeDynamicLimitAmountProvider.OPT_OUT_OF_HIGHER_LIMITS_FEATURE, 200L)
        when:
            def limitAmount = singaporeDynamicLimitAmountProvider.getLimitAmount(profile)
        then:
            limitAmount == BigDecimal.valueOf(20_000L)
        where:
            featureEnabled | duplicateProfileId | dupliteProfileCreatorClientId | duplicateProfileCountry
            true           | 200L               | "tigerbrokers-cards"          | Country.SG  // profileId is the same
            true           | 300L               | null                          | Country.SG  // not "tigerbroker"
            true           | 300L               | "tigerbrokers-cards"          | Country.US  // not Singapore country

    }

    @Unroll
    def "getLimitAmount returns the correct limit when profile PRIMARY_WP profile"() {
        given:
            def profileId = 200L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId])
            Profile duplicateProfile = ProfileFactory.aProfileWithProperties([id: 300L, creatorClientId: "tigerbrokers-cards", country: Country.SG])
            doReturn(List.of(duplicateProfile)).when(profileClient).getDuplicatesForProfile(profileId)
            doReturn(featureEnabled).when(featureServiceClient).assignForUser(SingaporeDynamicLimitAmountProvider.SPLIT_LIMITS_FEATURE, 10L)
            doReturn(false).when(featureServiceClient).isEnabledForProfile(SingaporeDynamicLimitAmountProvider.OPT_OUT_OF_HIGHER_LIMITS_FEATURE, 200L)
        when:
            def limitAmount = singaporeDynamicLimitAmountProvider.getLimitAmount(profile)
        then:
            limitAmount == actualLimitAmount
        where:
            featureEnabled || actualLimitAmount
            true           || BigDecimal.valueOf(15_000L)
            false          || BigDecimal.valueOf(5_000L)

    }

    @Unroll
    def "getLimitAmount returns the correct limit when optedOutOfHigherLimit featureEnabled"() {
        given:
            def profileId = 200L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, creatorClientId: "tigerbrokers-cards"])
            Profile duplicateProfile = ProfileFactory.aProfileWithProperties([id: duplicateProfileId, creatorClientId: dupliteProfileCreatorClientId, country: duplicateProfileCountry])
            doReturn(List.of(duplicateProfile)).when(profileClient).getDuplicatesForProfile(profileId)
            doReturn(featureEnabled).when(featureServiceClient).assignForUser(SingaporeDynamicLimitAmountProvider.SPLIT_LIMITS_FEATURE, 10L)
            doReturn(true).when(featureServiceClient).isEnabledForProfile(SingaporeDynamicLimitAmountProvider.OPT_OUT_OF_HIGHER_LIMITS_FEATURE, 200L)
        when:
            def limitAmount = singaporeDynamicLimitAmountProvider.getLimitAmount(profile)
        then:
            limitAmount == BigDecimal.valueOf(5_000L)
        where:
            featureEnabled | ProfileCreatorClientId | duplicateProfileId | dupliteProfileCreatorClientId | duplicateProfileCountry
            true           | null                   | 300L               | null                          | Country.SG  // NON_WP
            true           | null                   | 300L               | "tigerbrokers-cards"          | Country.SG  // PRIMARY_WP
            true           | "tigerbrokers-cards"   | 300L               | null                          | Country.SG  // EXTERNAL_WP
    }

}
