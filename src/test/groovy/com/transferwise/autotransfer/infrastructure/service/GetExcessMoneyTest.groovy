package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.feature.FeatureServiceClient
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
import ee.tw.rate.core.SimpleRateClient
import spock.lang.Specification
import spock.lang.Unroll

class GetExcessMoneyTest extends Specification {

    GetExcessMoney getExcessMoney
    ProfileClient profileClient
    BalanceClient balanceClient
    SimpleRateClient rateClient
    FeatureServiceClient featureServiceClient
    GetExcessMoneyRefundRule getExcessMoneyRefundRule
    SingaporeLimitProvider singaporeLimitProvider

    def setup() {
        profileClient = Mock(ProfileClient)
        balanceClient = Mock(BalanceClient)
        rateClient = Mock(SimpleRateClient)
        featureServiceClient = Mock(FeatureServiceClient)
        getExcessMoneyRefundRule = Mock(GetExcessMoneyRefundRule)
        singaporeLimitProvider = new SingaporeLimitProvider(profileClient, featureServiceClient)

        RateService rateService = new RateService(rateClient)
        getExcessMoney = new BalancesExcessMoneyConfiguration().getExcessMoney(
            new ProfileService(profileClient),
            new BalanceService(balanceClient, rateService),
            rateService,
            featureServiceClient,
            getExcessMoneyRefundRule
        )
    }

    @Unroll
    def "excess money condition service return the excess money for Singapore profiles with an excess of money"() {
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

    def "excess money condition service return the excess money for Singapore profiles with an excess of money - duplicate WP profiles present"() {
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

    def "excess money condition service return the excess money for TigerBroker profiles with an excess of money - duplicate WP profiles present"() {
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

    def "excess money condition service return empty for profiles without a cash balance"() {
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
    def "excess money condition service return empty for Singapore profiles without an excess of money"() {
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
    def "excess money condition service return excess money for Singapore profiles with an excess of money including jars"() {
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
    def "excess money condition service return null for Singapore profiles with only jars balances under limit"() {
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

    def "excess money condition service return excess money for Singapore profiles with only jars balances over limit"() {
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

    def "excess money condition service doesn't check limit for non-Singapore profiles"() {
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

    def "excess money condition service excludes investment balances"() {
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

    def "excess money condition service return the excess money + triggered rule for Malaysian profiles with an excess of money"() {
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
}
