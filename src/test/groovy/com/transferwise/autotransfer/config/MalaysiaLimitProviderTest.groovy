package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.limits.MalaysiaLimitProvider
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import spock.lang.Specification
import spock.lang.Unroll

import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.mock

class MalaysiaLimitProviderTest extends Specification {
    private MalaysiaLimitProvider limitProvider
    private Features features = mock(Features)
    private Profile profile = ProfileFactory.aProfileWithProperties()

    def setup() {
        limitProvider = new MalaysiaLimitProvider(features)
    }

    @Unroll
    def "returns limit #limit, trigger #trigger and target #target when lowered flag is #lowered and 50k flag is #increased"() {
        given:
            doReturn(lowered).when(features).isEnabledForProfile(MalaysiaLimitProvider.LOWERED_MALAYSIA_HOLD_LIMIT_FOR_INTERNAL_TESTING_FEATURE_FLAG, profile.id)
            doReturn(increased).when(features).assignForProfile(MalaysiaLimitProvider.MALAYSIA_HOLD_LIMIT_50K_FEATURE_FLAG, profile.id)
        expect:
            limitProvider.getLimitCurrency() == SiteCurrency.MYR
            limitProvider.getLimitAmount(profile) == BigDecimal.valueOf(limit)
            limitProvider.getRemediationTriggerAmount(profile) == BigDecimal.valueOf(trigger)
            limitProvider.getTargetBalanceAmountAfterExcessRefund(profile) == BigDecimal.valueOf(target)
        where:
            lowered | increased || limit  | trigger | target
            false   | false     || 20_000 | 20_001  | 19_900
            false   | true      || 50_000 | 50_001  | 49_900
            true    | false     || 100    | 100     | 19_900
            true    | true      || 100    | 100     | 49_900
    }
}
