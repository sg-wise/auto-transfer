package com.transferwise.autotransfer.infrastructure.service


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

    def setup() {
        getExcessMoney = Mock(GetExcessMoney)

        service = new HoldLimitExcessMoneyEligibilityService(getExcessMoney)
    }

    // Create a set of shared test parameters that can be used by both test methods
    static def testCaseParams() {
        return [
                // description               | profileCountry | isExcessMoney | eligibleForExcessMoney | eligibleForHoldLimitRemediation
                ["Singapore profile without excess money",  Country.SG, false, false, false],
                ["Malaysia profile without excess money",   Country.MY, false, false, false],
                ["Malaysia profile with excess money",      Country.MY, true,  false, true],
                ["Singapore profile with excess money",     Country.SG, true,  true, false]
        ]
    }

    @Unroll
    def "isDepositEligibleForExcessMoneyCheck correctly chooses task type #description"() {
        given:
            ExcessMoney singaporeExcessMoney = excessMoney(SiteCurrency.SGD, getDefaultTestRuleForSingapore())
            ExcessMoney malaysiaExcessMoney = excessMoney(SiteCurrency.MYR, getDefaultTestRuleForMalaysia())
            ExcessMoney excessMoneyForProfile = profileCountry == Country.MY ? malaysiaExcessMoney : singaporeExcessMoney
            Optional<ExcessMoney> excessMoney = isExcessMoney ? Optional.of(excessMoneyForProfile) : Optional.empty()
        when:
            def eligibleForExcessMoneyCheck = service.isDepositEligibleForExcessMoneyCheck(PROFILE_ID, SiteCurrency.MYR)
        then:
            eligibleForExcessMoneyCheck == expectedEligibility
            1 * getExcessMoney.execute(PROFILE_ID, SiteCurrency.MYR) >> excessMoney
        where:
            [description, profileCountry, isExcessMoney, expectedEligibility, _] << testCaseParams()

    }

    @Unroll
    def "isDepositEligibleForHoldLimitRemediation correctly chooses task type #description"() {
        given:
            ExcessMoney singaporeExcessMoney = excessMoney(SiteCurrency.SGD, getDefaultTestRuleForSingapore())
            ExcessMoney malaysiaExcessMoney = excessMoney(SiteCurrency.MYR, getDefaultTestRuleForMalaysia())
            ExcessMoney excessMoneyForProfile = profileCountry == Country.MY ? malaysiaExcessMoney : singaporeExcessMoney
            Optional<ExcessMoney> excessMoney = isExcessMoney ? Optional.of(excessMoneyForProfile) : Optional.empty()
        when:
            def holdLimitRemediationResult = service.isDepositEligibleForHoldLimitRemediation(PROFILE_ID, SiteCurrency.MYR)
        then:
            holdLimitRemediationResult == expectedHoldLimitRemediationResult
            1 * getExcessMoney.execute(PROFILE_ID, SiteCurrency.MYR) >> excessMoney
        where:
        [description, profileCountry, isExcessMoney, _, expectedHoldLimitRemediationResult] << testCaseParams()
    }

    def static excessMoney(SiteCurrency currency, ExcessMoneyRefundRule rule) {
        return new ExcessMoney(rule,
            new MoneyValue(BigDecimal.TEN, currency),
            new MoneyValue(BigDecimal.TEN, currency),
            ProfileFactory.aProfileWithProperties([id: PROFILE_ID]))
    }
}
