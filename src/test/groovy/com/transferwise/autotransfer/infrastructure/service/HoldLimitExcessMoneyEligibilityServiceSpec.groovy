package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.util.Feature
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
    Features features

    def setup() {
        getExcessMoney = Mock(GetExcessMoney)
        features = Mock(Features)

        service = new HoldLimitExcessMoneyEligibilityService(getExcessMoney, features)
    }

    // Create a set of shared test parameters that can be used by both test methods
    static def testCaseParams() {
        return [
                // description               | profileCountry | isExcessMoney | eligibleForExcessMoney | eligibleForHoldLimitRemediation | featureEnabled | creatorClientId
                ["Singapore profile without excess money",                  Country.SG, false, false, false, false, null],
                ["Malaysia profile without excess money",                   Country.MY, false, false, false, false, null],
                ["Malaysia profile with excess money",                      Country.MY, true,  false, true,  false, null],
                ["Singapore profile with excess money but feature disabled", Country.SG, true,  true,  false, false, null],
                ["Singapore profile with excess money and feature enabled",  Country.SG, true,  false, true,  true,  null],
                ["Singapore partner profile with excess money and feature enabled", Country.SG, true, true, false, true, "tigerbroker-cards"]
        ]
    }

    @Unroll
    def "isDepositEligibleForExcessMoneyCheck correctly chooses task type #description"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties([id: PROFILE_ID, country: profileCountry, creatorClientId: creatorClientId])
            ExcessMoney singaporeExcessMoney = excessMoney(SiteCurrency.SGD, getDefaultTestRuleForSingapore(), profile)
            ExcessMoney malaysiaExcessMoney = excessMoney(SiteCurrency.MYR, getDefaultTestRuleForMalaysia(), profile)
            ExcessMoney excessMoneyForProfile = profileCountry == Country.MY ? malaysiaExcessMoney : singaporeExcessMoney
            Optional<ExcessMoney> excessMoney = isExcessMoney ? Optional.of(excessMoneyForProfile) : Optional.empty()
            SiteCurrency depositCurrency = profileCountry == Country.MY ? SiteCurrency.MYR : SiteCurrency.SGD
        when:
            def eligibleForExcessMoneyCheck = service.isDepositEligibleForExcessMoneyCheck(PROFILE_ID, depositCurrency)
        then:
            eligibleForExcessMoneyCheck == expectedEligibility
            1 * getExcessMoney.execute(PROFILE_ID, depositCurrency) >> excessMoney
            if (isExcessMoney && profileCountry == Country.SG && creatorClientId == null) {
                1 * features.assignForProfile(Feature.SG_HOLD_LIMIT_REMEDIATION_FEATURE, PROFILE_ID) >> featureEnabled
            }
        where:
            [description, profileCountry, isExcessMoney, expectedEligibility, _, featureEnabled, creatorClientId] << testCaseParams()

    }

    @Unroll
    def "isDepositEligibleForHoldLimitRemediation correctly chooses task type #description"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties([id: PROFILE_ID, country: profileCountry, creatorClientId: creatorClientId])
            ExcessMoney singaporeExcessMoney = excessMoney(SiteCurrency.SGD, getDefaultTestRuleForSingapore(), profile)
            ExcessMoney malaysiaExcessMoney = excessMoney(SiteCurrency.MYR, getDefaultTestRuleForMalaysia(), profile)
            ExcessMoney excessMoneyForProfile = profileCountry == Country.MY ? malaysiaExcessMoney : singaporeExcessMoney
            Optional<ExcessMoney> excessMoney = isExcessMoney ? Optional.of(excessMoneyForProfile) : Optional.empty()
            SiteCurrency depositCurrency = profileCountry == Country.MY ? SiteCurrency.MYR : SiteCurrency.SGD
        when:
            def holdLimitRemediationResult = service.isDepositEligibleForHoldLimitRemediation(PROFILE_ID, depositCurrency)
        then:
            holdLimitRemediationResult == expectedHoldLimitRemediationResult
            1 * getExcessMoney.execute(PROFILE_ID, depositCurrency) >> excessMoney
            if (isExcessMoney && profileCountry == Country.SG && creatorClientId == null) {
                1 * features.assignForProfile(Feature.SG_HOLD_LIMIT_REMEDIATION_FEATURE, PROFILE_ID) >> featureEnabled
            } else if (isExcessMoney && profileCountry == Country.MY) {
                0 * features.assignForProfile(_, _)
            }
        where:
            [description, profileCountry, isExcessMoney, _, expectedHoldLimitRemediationResult, featureEnabled, creatorClientId] << testCaseParams()
    }

    def "isDepositEligibleForHoldLimitRemediation returns false for Malaysia micro-breach below remediation trigger"() {
        given:
            def profile = ProfileFactory.aProfileWithProperties([id: PROFILE_ID, country: Country.MY])
            // Excess of 100.99 MYR means actual balance = 19,900 + 100.99 = 20,000.99 which is below 20,001 trigger
            def microBreachExcessMoney = new ExcessMoney(
                getDefaultTestRuleForMalaysia(),
                new MoneyValue(new BigDecimal("100.99"), SiteCurrency.MYR),
                new MoneyValue(new BigDecimal("100.99"), SiteCurrency.MYR),
                profile)
        when:
            def result = service.isDepositEligibleForHoldLimitRemediation(PROFILE_ID, SiteCurrency.MYR)
        then:
            result == false
            1 * getExcessMoney.execute(PROFILE_ID, SiteCurrency.MYR) >> Optional.of(microBreachExcessMoney)
    }

    def static excessMoney(SiteCurrency currency, ExcessMoneyRefundRule rule, def profile) {
        // Excess must be large enough so that actualBalance (excess + targetBalance) exceeds the remediation trigger
        // For MY: 200 + 19,900 = 20,100 > 20,001. For SG: 200 + 5,000 = 5,200 > 5,000.
        def excessAmount = BigDecimal.valueOf(200)
        return new ExcessMoney(rule,
            new MoneyValue(excessAmount, currency),
            new MoneyValue(excessAmount, currency),
            profile)
    }
}
