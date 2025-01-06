package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.common.domain.Country
import org.springframework.beans.factory.annotation.Autowired

class GetExcessMoneyRefundRuleIntSpec extends BaseIntegrationSpec {
    @Autowired
    GetExcessMoneyRefundRule getRefundRule

    def "isApplicable"() {
        when:
            boolean result = getRefundRule.hasApplicableRule(ProfileFactory.aProfileWithProperties([country: profileCountry]), inputCountry)

        then:
            result == expected

        where:
            profileCountry | inputCountry || expected
            Country.SG     | Country.SG   || true
            Country.MY     | Country.MY   || true
            Country.US     | Country.MY   || false
            Country.MY     | Country.US   || false
    }
}
