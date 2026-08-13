package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.client.mmruleexecutor.InternalMmRuleExecutorClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.limits.JapanLimitProvider
import com.transferwise.common.domain.Country
import com.transferwise.t4b.partnersmanagement.client.core.PartnersManagementConfigStore
import com.transferwise.t4b.partnersmanagement.client.core.domain.ConfigItem
import com.transferwise.t4b.partnersmanagement.client.core.domain.Partner
import spock.lang.Specification

import static org.mockito.Mockito.mock
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.verifyNoInteractions

class JapanLimitProviderTest extends Specification {

    private JapanLimitProvider japanLimitProvider
    private InternalMmRuleExecutorClient mmRuleExecutorClient
    private PartnersManagementConfigStore configStore

    def setup() {
        mmRuleExecutorClient = mock(InternalMmRuleExecutorClient)
        configStore = mock(PartnersManagementConfigStore)
        japanLimitProvider = new JapanLimitProvider(mmRuleExecutorClient, configStore)
    }

    def "returns default 1M JPY limit when Partner Hub override is not enabled (fail-closed)"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties([id: 100L, country: Country.JP])
            doReturn(Set.of()).when(configStore).getPartnersByConfigKeyAndValue("override-jpy-limit", "true")
            doReturn(null).when(mmRuleExecutorClient).getProfileLimit(100L, "HOLD_JPY_LIMITS")

        when:
            def limit = japanLimitProvider.getLimitAmount(profile)

        then:
            limit == JapanLimitProvider.DEFAULT_JPY_HOLDING_LIMIT
    }

    def "returns 150M JPY FSA licence limit when Partner Hub override is enabled"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties([id: 200L, country: Country.JP])
            def overridePartner = new Partner("sbps", Set.of(new ConfigItem("3pp-profile-ids", Set.of("200"))))
            doReturn(Set.of(overridePartner)).when(configStore).getPartnersByConfigKeyAndValue("override-jpy-limit", "true")

        when:
            def limit = japanLimitProvider.getLimitAmount(profile)

        then:
            limit == BigDecimal.valueOf(150_000_000)
            verifyNoInteractions(mmRuleExecutorClient)
    }

    def "getTargetBalanceAmountAfterExcessRefund returns 99% of the limit when override is disabled"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties([id: 300L, country: Country.JP])
            doReturn(Set.of()).when(configStore).getPartnersByConfigKeyAndValue("override-jpy-limit", "true")
            doReturn(null).when(mmRuleExecutorClient).getProfileLimit(300L, "HOLD_JPY_LIMITS")

        when:
            def target = japanLimitProvider.getTargetBalanceAmountAfterExcessRefund(profile)

        then:
            target == BigDecimal.valueOf(1_000_000).multiply(BigDecimal.valueOf(0.99))
    }

    def "getTargetBalanceAmountAfterExcessRefund returns 148.5M JPY when override is enabled"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties([id: 400L, country: Country.JP])
            def overridePartner = new Partner("sbps", Set.of(new ConfigItem("3pp-profile-ids", Set.of("400"))))
            doReturn(Set.of(overridePartner)).when(configStore).getPartnersByConfigKeyAndValue("override-jpy-limit", "true")

        when:
            def target = japanLimitProvider.getTargetBalanceAmountAfterExcessRefund(profile)

        then:
            target == BigDecimal.valueOf(150_000_000).multiply(BigDecimal.valueOf(0.99))
    }
}
