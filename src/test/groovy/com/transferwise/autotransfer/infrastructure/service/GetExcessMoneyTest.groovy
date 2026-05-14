package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.config.BalancesExcessMoneyConfiguration
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.infrastructure.service.common.RateService
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule
import com.transferwise.autotransfer.infrastructure.service.limits.SingaporeLimitProvider
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import ee.tw.rate.core.SimpleRateClient
import spock.lang.Specification
import spock.lang.Unroll

class GetExcessMoneyTest extends Specification {

    GetExcessMoney getExcessMoney
    ProfileClient profileClient
    BalanceClient balanceClient
    SimpleRateClient rateClient
    Features featureServiceClient
    GetExcessMoneyRefundRule getExcessMoneyRefundRule
    SingaporeLimitProvider singaporeLimitProvider

    def setup() {
        profileClient = Mock(ProfileClient)
        balanceClient = Mock(BalanceClient)
        rateClient = Mock(SimpleRateClient)
        featureServiceClient = Mock(Features)
        getExcessMoneyRefundRule = Mock(GetExcessMoneyRefundRule)
        singaporeLimitProvider = new SingaporeLimitProvider(profileClient, featureServiceClient)

        RateService rateService = new RateService(rateClient)
        getExcessMoney = new BalancesExcessMoneyConfiguration().getExcessMoney(
            new ProfileService(profileClient),
            new BalanceService(balanceClient, rateService),
            rateService,
            getExcessMoneyRefundRule
        )
    }

    @Unroll
    def "GetExcessMoney return the excess money for Singapore profiles with an excess of money"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(6000), SiteCurrency.EUR, true, true), // 18_000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.USD, true, true) // 8_000 SGD
            ]

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = getExcessMoney.execute(
                10L,
                SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            2 * profileClient.getDuplicatesForProfile(*_) >> List.of()
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))

        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(1210) // (6_000 SGD over limit + 50 SGD buffer) * 0.2 = 1_210 EUR
    }

    def "getExcessMoney return the excess money for Singapore profiles with an excess of money - duplicate WP profiles present"() {
        given:
            // This balance has 15k limit
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(5500), SiteCurrency.EUR, true, true), // 16500 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, true) // 2000 SGD
            ]
            // This balance has 5k limit
            def balanceValues1 = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, true), // 2000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(0), SiteCurrency.USD, true, true) // 0 SGD
            ]

            balanceClient.getProfileBalances(10L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues
            balanceClient.getProfileBalances(50L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues1

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
            profileClient.getDuplicatesForProfile(10L) >> List.of(
                ProfileFactory.aProfileWithProperties([id: 50L, country: Country.SG, creatorClientId: "tigerbrokers-cards"]),
            )
        when:
            def excessMoney = getExcessMoney.execute(
                10L,
                SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            2 * profileClient.getDuplicatesForProfile(*_) >> List.of(
                ProfileFactory.aProfileWithProperties([id: 50L, country: Country.SG, creatorClientId: "tigerbrokers-cards"]),
            )
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(710) // (3500 SGD over limit + 50 SGD buffer) * 0.2 = 710 EUR
    }

    def "getExcessMoney return the excess money for TigerBroker profiles with an excess of money - duplicate WP profiles present"() {
        given:
            // This balance has 5k limit
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.EUR, true, true), // 4500 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, true) // 2000 SGD
            ]
            // This balance has 15k limit
            def balanceValues1 = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.EUR, true, true), // 12000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(0), SiteCurrency.USD, true, true) // 0 SGD
            ]

            balanceClient.getProfileBalances(50L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues
            balanceClient.getProfileBalances(10L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues1

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = getExcessMoney.execute(
                50L,
                SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(50L) >> ProfileFactory.aProfileWithProperties([id: 50L, country: Country.SG, creatorClientId: "tigerbrokers-cards"])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(310) // (1500 SGD over limit + 50 SGD buffer) * 0.2 = 310 EUR
    }

    def "getExcessMoney return empty for profiles without a cash balance"() {
        given:
            balanceClient.getProfileBalances(*_) >> []
        when:
            def excessMoney = getExcessMoney.execute(10L, SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
        and:
            excessMoney.isEmpty()
        and:
            noExceptionThrown()
    }

    @Unroll
    def "getExcessMoney return empty for Singapore profiles without an excess of money"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(eurBalance), SiteCurrency.EUR, true, true), // 3000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(usdBalance), SiteCurrency.USD, true, true) // 2000 SGD
            ]

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = getExcessMoney.execute(
                10L,
                SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * profileClient.getDuplicatesForProfile(*_) >> List.of()
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
        and:
            excessMoney.isEmpty()
        where:
            featureEnabled | eurBalance | usdBalance
            false          | 1000       | 1000
            true           | 4000       | 4000
    }

    @Unroll
    def "getExcessMoney return excess money for Singapore profiles with an excess of money including jars"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2000), SiteCurrency.EUR, true, true), // 6000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.USD, true, true), // 8000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(12000), SiteCurrency.SGD, true, false), // 12000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.SGD, true, false, true), // 3000 SGD
            ]

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = getExcessMoney.execute(
                10L,
                SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            2 * profileClient.getDuplicatesForProfile(*_) >> List.of()
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(1210) // (6000 SGD over limit + 50 SGD buffer) * 0.2 = 1210 EUR
    }

    @Unroll
    def "getExcessMoney return null for Singapore profiles with only jars balances under limit"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(eurBalance), SiteCurrency.EUR, true, false, true), // 1500 SGD (Jars)
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(usdBalance), SiteCurrency.USD, true, false, true), // 2000 SGD (Jars)
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(sgdBalance), SiteCurrency.SGD, true, false, true) // 1500 SGD (Jars)

            ]

            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = getExcessMoney.execute(
                10L,
                SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * profileClient.getDuplicatesForProfile(*_) >> List.of()
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
        and:
            excessMoney.isEmpty()
        where:
            featureEnabled | eurBalance | usdBalance | sgdBalance
            false          | 500        | 1000       | 3000
            true           | 2000       | 4000       | 12000
    }

    def "getExcessMoney return excess money for Singapore profiles with only jars balances over limit"() {
        given:
            // All balances are jars.
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.EUR, true, false, true), // 12000 SGD (Jars)
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2000), SiteCurrency.USD, true, false, true), // 4000 SGD (Jars)
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(6000), SiteCurrency.SGD, true, false, true) // 6000 SGD (Jars)
            ]

            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = getExcessMoney.execute(
                10L,
                SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10) >> ProfileFactory.aProfileWithProperties([country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * profileClient.getDuplicatesForProfile(*_) >> List.of()
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
        and:
            excessMoney.isEmpty()
    }

    def "getExcessMoney doesn't check limit for non-Singapore profiles"() {
        given:
            profileClient.getProfileById(10) >> ProfileFactory.aProfileWithProperties([country: Country.GB])
            getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.empty()
        when:
            def excessMoney = getExcessMoney.execute(
                10L,
                SiteCurrency.EUR)
        then:
            0 * balanceClient.getProfileBalances(*_)
        and:
            excessMoney.isEmpty()
    }

    def "getExcessMoney excludes investment balances"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, true, true), // 1500 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, true, false), // 1500 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.USD, true, false), // 1000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.SGD, true, false, true) // 1500 SGD
            ]

            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = getExcessMoney.execute(
                10L,
                SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10) >> ProfileFactory.aProfileWithProperties([country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * profileClient.getDuplicatesForProfile(*_) >> List.of()
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
        and:
            excessMoney.isEmpty()
    }

    def "getExcessMoney return the excess money + triggered rule for Malaysian profiles with an excess of money"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.EUR, true, true), // ~ 15000 MYR
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2500), SiteCurrency.USD, true, true) // ~ 10000 MYR
            ]

            def profileId = 10L
            def profile = ProfileFactory.aProfileWithProperties([country: Country.MY])

        when:
            def excessMoney = getExcessMoney.execute(
                profileId,
                SiteCurrency.EUR).get()

        then:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(1020)  // 3000EUR + 2500USD - 20_000MYR(limit) + 100MYR(buffer) = 5100 MYR = 1020 EUR
            excessMoney.triggeredRule.limitCurrency == SiteCurrency.MYR
            excessMoney.triggeredRule.getLimitAmount(profile) == 20_000
            excessMoney.triggeredRule.getTargetBalanceAmountAfterExcessRefund(profile) == 19_900

        and:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForMalaysia())

        and:
            _ * rateClient.getRate(SiteCurrency.USD, SiteCurrency.MYR) >> new SimpleRateImpl(4)
            _ * rateClient.getRate(SiteCurrency.EUR, SiteCurrency.MYR) >> new SimpleRateImpl(5)
            _ * rateClient.getRate(SiteCurrency.MYR, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
    }

    def "getBalanceValueForAllDuplicateProfilesOptional aggregates balances from main and duplicate profiles correctly"() {
        given:
            def mainProfileBalance = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, true)
            ]
            def duplicateProfileBalance = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, true, true)
            ]

            def mainProfile = ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            def duplicateProfile = ProfileFactory.aProfileWithProperties([id: 20L, country: Country.SG])
            def duplicateProfile2 = ProfileFactory.aProfileWithProperties([id: 20L, country: Country.JP]) // should be ignored

            profileClient.getProfileById(10L) >> mainProfile
            profileClient.getDuplicatesForProfile(10L) >> [duplicateProfile, duplicateProfile2]
            balanceClient.getProfileBalances(10L, _) >> mainProfileBalance
            balanceClient.getProfileBalances(20L, _) >> duplicateProfileBalance

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.33)

            featureServiceClient.assignForProfile(SingaporeLimitProvider.WP_SHARED_HOLD_LIMIT_ENABLED, 10L) >> false

        when:
            def result = getExcessMoney.execute(10L, SiteCurrency.EUR)

        then:
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))

        and:
            // Should aggregate 1000 EUR (main) + 500 EUR (duplicate) = 1500 EUR = 4500 SGD total
            // Since this is under the 20k SGD limit, should return empty
            result.isEmpty()
    }

    def "getBalanceValueForAllDuplicateProfilesOptional handles empty duplicate profile balances"() {
        given:
            def mainProfileBalance = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(8000), SiteCurrency.EUR, true, true) // 24000 SGD
            ]
            def emptyDuplicateBalance = []

            def mainProfile = ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            def duplicateProfile = ProfileFactory.aProfileWithProperties([id: 20L, country: Country.SG])

            profileClient.getProfileById(10L) >> mainProfile
            profileClient.getDuplicatesForProfile(10L) >> [duplicateProfile]
            balanceClient.getProfileBalances(10L, _) >> mainProfileBalance
            balanceClient.getProfileBalances(20L, _) >> emptyDuplicateBalance

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.33)

            featureServiceClient.assignForProfile(SingaporeLimitProvider.WP_SHARED_HOLD_LIMIT_ENABLED, 10L) >> true

        when:
            def result = getExcessMoney.execute(10L, SiteCurrency.EUR)

        then:
            2 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))

        and:
            // Should only count main profile balance: 8000 EUR = 24000 SGD, which exceeds 20k limit
            result.isPresent()
            result.get().excessAmount.value == BigDecimal.valueOf(1336.5) // Approximate calculation
    }

    def "willAmountBreachLimit excludes new amounts when currency has STANDARD+INVESTED balance"() {
        given:
            def profileId = 10L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.SG])

            // Profile has STANDARD+INVESTED balance in EUR, plus STANDARD+NOT_INVESTED cash balance near limit
            def existingBalances = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(5000), SiteCurrency.EUR, BalanceTypeValue.STANDARD, true, true, true), // 15000 SGD, INVESTED
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(19500), SiteCurrency.SGD, BalanceTypeValue.STANDARD, true, true, false)  // 19500 SGD, NOT_INVESTED (cash balance)
            ]

            // Large new amount in EUR should be excluded because EUR has STANDARD+INVESTED balance
            def newAmounts = [
                new MoneyValue(BigDecimal.valueOf(10000), SiteCurrency.EUR) // Would be 30000 SGD if counted, but excluded
            ]

            balanceClient.getProfileBalances(profileId, _ as BalancesQuery) >> existingBalances
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)

        when:
            def result = getExcessMoney.willAmountBreachLimit(profileId, newAmounts)

        then:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
            featureServiceClient.assignForProfile(SingaporeLimitProvider.WP_SHARED_HOLD_LIMIT_ENABLED, profileId) >> true
        and:
            // Cash balance: 19500 SGD
            // New amounts checked: 0 (EUR excluded because currency has STANDARD+INVESTED balance)
            // Total: 19500 + 0 = 19500 SGD < 20000 limit, so should NOT breach
            !result
    }

    def "willAmountBreachLimit includes new amounts when currency has SAVINGS+INVESTED balance (not STANDARD)"() {
        given:
            def profileId = 10L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.SG])

            // Profile has SAVINGS+INVESTED balance in EUR (not STANDARD, so won't cause exclusion)
            def existingBalances = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(5000), SiteCurrency.EUR, BalanceTypeValue.SAVINGS, true, true, true), // 15000 SGD, SAVINGS+INVESTED
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(19500), SiteCurrency.SGD, BalanceTypeValue.STANDARD, true, true, false)  // 19500 SGD, STANDARD+NOT_INVESTED (cash)
            ]

            // New amount in EUR should be included because only STANDARD+INVESTED causes exclusion
            def newAmounts = [
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR) // 3000 SGD, should be included
            ]

            balanceClient.getProfileBalances(profileId, _ as BalancesQuery) >> existingBalances
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)

        when:
            def result = getExcessMoney.willAmountBreachLimit(profileId, newAmounts)

        then:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
            featureServiceClient.assignForProfile(SingaporeLimitProvider.WP_SHARED_HOLD_LIMIT_ENABLED, profileId) >> true
        and:
            // Cash balance: 19500 SGD
            // New amounts checked: 1000 EUR = 3000 SGD (included because SAVINGS+INVESTED doesn't cause exclusion)
            // Total: 19500 + 3000 = 22500 SGD > 20000 limit, so should breach
            result
    }

    def "willAmountBreachLimit includes new amounts when currency has no INVESTED balance"() {
        given:
            def profileId = 10L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.SG])

            // Profile has STANDARD+NOT_INVESTED balance in EUR (no invested balance)
            def existingBalances = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, BalanceTypeValue.STANDARD, true, true, false), // 1500 SGD, NOT_INVESTED
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(17000), SiteCurrency.SGD, BalanceTypeValue.STANDARD, true, true, false)  // 17000 SGD, NOT_INVESTED (cash)
            ]

            // New amount in EUR should be included because EUR has no INVESTED balance
            def newAmounts = [
                new MoneyValue(BigDecimal.valueOf(600), SiteCurrency.EUR) // 1800 SGD
            ]

            balanceClient.getProfileBalances(profileId, _ as BalancesQuery) >> existingBalances
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            profileClient.getDuplicatesForProfile(profileId) >> []

        when:
            def result = getExcessMoney.willAmountBreachLimit(profileId, newAmounts)

        then:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * getExcessMoneyRefundRule.getApplicableRule(_) >> Optional.of(ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))
            featureServiceClient.assignForProfile(SingaporeLimitProvider.WP_SHARED_HOLD_LIMIT_ENABLED, profileId) >> true
        and:
            // Cash balance: 1500 + 17000 = 18500 SGD (below limit)
            // New amounts checked: 600 EUR = 1800 SGD (included because EUR has no INVESTED balance)
            // Total: 18500 + 1800 = 20300 SGD > 20000 limit, so should breach
            result
    }
}
