package com.transferwise.autotransfer.infrastructure.service


import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification
import spock.lang.Unroll
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForMalaysia
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore

class HoldLimitExcessMoneyEligibilityServiceSpec extends Specification {

    private static Long PROFILE_ID = 10L

    HoldLimitExcessMoneyEligibilityService service
    GetExcessMoney getExcessMoney
    Features featureServiceClient

    def setup() {
        featureServiceClient = Mock(Features)
        getExcessMoney = Mock(GetExcessMoney)

        service = new HoldLimitExcessMoneyEligibilityService(getExcessMoney, featureServiceClient)
    }

    // Create a set of shared test parameters that can be used by both test methods
    static def testCaseParams() {
        return [
                // description               | profileCountry | isExcessMoney | isFeatureEnabled | eligibleForExcessMoney | eligibleForHoldLimitRemediation
                ["Singapore profile without excess money",                  Country.SG, false, true,  false, false],
                ["Malaysia profile without excess money",                   Country.MY, false, true,  false, false],
                ["Singapore profile with excess money",                     Country.SG, true,  true,  true,  false],
                ["Malaysia profile with excess money and feature disabled", Country.MY, true,  false, true,  false],
                ["Malaysia profile with excess money and feature enabled",  Country.MY, true,  true,  false, true]
        ]
    }

    @Unroll
    def "isDepositEligibleForExcessMoneyCheck correctly chooses task type #description"() {
        given:
            ExcessMoney singaporeExcessMoney = excessMoney(SiteCurrency.SGD, getDefaultTestRuleForSingapore())
            ExcessMoney malaysiaExcessMoney = excessMoney(SiteCurrency.MYR, getDefaultTestRuleForMalaysia())
            ExcessMoney excessMoneyForProfile = profileCountry == Country.MY ? malaysiaExcessMoney : singaporeExcessMoney
            Optional<ExcessMoney> excessMoney = isExcessMoney ? Optional.of(excessMoneyForProfile) : Optional.empty()
            Long featureServiceCallCount = isExcessMoney ? 1L : 0L
        when:
            def excessMoneyResult = service.isDepositEligibleForExcessMoneyCheck(PROFILE_ID, SiteCurrency.MYR)
        then:
            excessMoneyResult == expectedExcessMoneyResult
            1 * getExcessMoney.execute(PROFILE_ID, SiteCurrency.MYR) >> excessMoney
            featureServiceCallCount * featureServiceClient.assignForProfile("myr-hold-limit-remediation-rollout-enabled", PROFILE_ID) >> isFeatureEnabled
        where:
            [description, profileCountry, isExcessMoney, isFeatureEnabled, expectedExcessMoneyResult, _] << testCaseParams()

    }

    @Unroll
    def "isDepositEligibleForHoldLimitRemediation correctly chooses task type #description"() {
        given:
            ExcessMoney singaporeExcessMoney = excessMoney(SiteCurrency.SGD, getDefaultTestRuleForSingapore())
            ExcessMoney malaysiaExcessMoney = excessMoney(SiteCurrency.MYR, getDefaultTestRuleForMalaysia())
            ExcessMoney excessMoneyForProfile = profileCountry == Country.MY ? malaysiaExcessMoney : singaporeExcessMoney
            Optional<ExcessMoney> excessMoney = isExcessMoney ? Optional.of(excessMoneyForProfile) : Optional.empty()
            Long featureServiceCallCount = isExcessMoney ? 1L : 0L
        when:
            def holdLimitRemediationResult = service.isDepositEligibleForHoldLimitRemediation(PROFILE_ID, SiteCurrency.MYR)
        then:
            holdLimitRemediationResult == expectedHoldLimitRemediationResult
            1 * getExcessMoney.execute(PROFILE_ID, SiteCurrency.MYR) >> excessMoney
            featureServiceCallCount * featureServiceClient.assignForProfile("myr-hold-limit-remediation-rollout-enabled", PROFILE_ID) >> isFeatureEnabled
        where:
        [description, profileCountry, isExcessMoney, isFeatureEnabled, _, expectedHoldLimitRemediationResult] << testCaseParams()
    }

    def static excessMoney(SiteCurrency currency, ExcessMoneyRefundRule rule) {
        return new ExcessMoney(rule,
            new MoneyValue(BigDecimal.TEN, currency),
            new MoneyValue(BigDecimal.TEN, currency),
            ProfileFactory.aProfileWithProperties([id: PROFILE_ID]))
    }
}
