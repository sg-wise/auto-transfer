package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.limits.MalaysiaLimitProvider
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import spock.lang.Specification

import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.mock

class MalaysiaLimitProviderTest extends Specification {
    private MalaysiaLimitProvider limitProvider
    private Features features = mock(Features)
    private Profile profile = ProfileFactory.aProfileWithProperties()

    def setup() {
        limitProvider = new MalaysiaLimitProvider(features)
    }

    def "getLimitAmount returns the current limit when features not set"() {
        when:
            def limitAmount = limitProvider.getLimitAmount(profile)
            def limitCcy = limitProvider.getLimitCurrency()
            def targetBalanceAmountAfterExcessRefund = limitProvider.getTargetBalanceAmountAfterExcessRefund(profile)
        then:
            limitAmount == BigDecimal.valueOf(20_000)
            limitCcy == SiteCurrency.MYR
            targetBalanceAmountAfterExcessRefund == BigDecimal.valueOf(19_900)
    }

    def "getLimitAmount returns the current limit when feature flag is turned on"() {
        given:
            doReturn(true).when(features).isEnabledForProfile(MalaysiaLimitProvider.LOWERED_MALAYSIA_HOLD_LIMIT_FOR_INTERNAL_TESTING_FEATURE_FLAG, profile.id)
        when:
            def limitAmount = limitProvider.getLimitAmount(profile)
            def limitCcy = limitProvider.getLimitCurrency()
            def targetBalanceAmountAfterExcessRefund = limitProvider.getTargetBalanceAmountAfterExcessRefund(profile)
        then:
            limitAmount == BigDecimal.valueOf(100)
            limitCcy == SiteCurrency.MYR
            targetBalanceAmountAfterExcessRefund == BigDecimal.valueOf(19_900)
    }

    def "getRemediationTriggerAmount returns 20001 when feature flag is not set"() {
        when:
            def remediationTrigger = limitProvider.getRemediationTriggerAmount(profile)
        then:
            remediationTrigger == BigDecimal.valueOf(20_001)
    }

    def "getRemediationTriggerAmount returns lowered limit when feature flag is turned on"() {
        given:
            doReturn(true).when(features).isEnabledForProfile(MalaysiaLimitProvider.LOWERED_MALAYSIA_HOLD_LIMIT_FOR_INTERNAL_TESTING_FEATURE_FLAG, profile.id)
        when:
            def remediationTrigger = limitProvider.getRemediationTriggerAmount(profile)
        then:
            remediationTrigger == BigDecimal.valueOf(100)
    }
}
