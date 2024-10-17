package com.transferwise.autotransfer.infrastructure.service


import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.config.BalancesExcessMoneyConfiguration
import com.transferwise.autotransfer.config.SingaporeDynamicLimitAmountProvider
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.query.GetAvailableFundsQuery
import com.wise.balance.interfaces.response.AvailableFundsResponse
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import ee.tw.rate.core.SimpleRateClient
import spock.lang.Ignore
import spock.lang.Specification
import spock.lang.Unroll

class ExcessMoneyConditionServiceTest extends Specification {

    ExcessMoneyConditionService excessMoneyConditionService
    ProfileClient profileClient
    BalanceClient balanceClient
    SimpleRateClient rateClient
    FeatureServiceClient featureServiceClient
    SingaporeDynamicLimitAmountProvider singaporeDynamicLimitAmountProvider

    def setup() {
        profileClient = Mock(ProfileClient)
        balanceClient = Mock(BalanceClient)
        rateClient = Mock(SimpleRateClient)
        featureServiceClient = Mock(FeatureServiceClient)
        singaporeDynamicLimitAmountProvider = new SingaporeDynamicLimitAmountProvider(profileClient, featureServiceClient)

        excessMoneyConditionService = new BalancesExcessMoneyConfiguration().excessMoneyConditionService(
            profileClient,
            balanceClient,
            rateClient,
            featureServiceClient,
            singaporeDynamicLimitAmountProvider
        )
    }

    @Ignore
    def "excess money condition service returns excess money checking duplicate profile with smallest non-partner balance for a SG partner deposit"() {
        given:
            Long depositorPartnerProfileId = 10L

        and:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, true), // 4000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.USD, true, true) // 1000 SGD
            ]
            def balanceValues2 = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, true, true), // 2000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(0), SiteCurrency.USD, true, true) // 0 SGD
            ]
            def balanceValues3 = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, true), // 4000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(0), SiteCurrency.USD, true, true) // 0 SGD
            ]

            balanceClient.getProfileBalances(10L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues
            balanceClient.getProfileBalances(30L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues2
            balanceClient.getProfileBalances(50L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues3

        and:
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(4)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.25)

        when:
            Optional<ExcessMoney> result = excessMoneyConditionService.getExcessMoney(depositorPartnerProfileId, SiteCurrency.EUR)

        then:
            1 * profileClient.getProfileById(depositorPartnerProfileId) >> ProfileFactory.aProfileWithProperties([id: depositorPartnerProfileId, country: Country.SG, creatorClientId: "tigerbrokers-cards"])
            1 * profileClient.getDuplicatesForProfile(depositorPartnerProfileId) >> List.of(
                ProfileFactory.aProfileWithProperties([id: 30L, country: Country.SG]),
                ProfileFactory.aProfileWithProperties([id: 40L, country: Country.MY]),
                ProfileFactory.aProfileWithProperties([id: 50L, country: Country.SG]),
                ProfileFactory.aProfileWithProperties([id: 60L, country: Country.SG, creatorClientId: 'tigerbrokers-cards'])
            )

            result.get().getProfile().getId() == 10L
            result.get().getExcessAmount().getCurrency() == SiteCurrency.EUR
            result.get().getExcessAmount().getValue() == 500
            result.get().getTriggeredRule() != null
    }

    @Ignore
    def "excess money condition service returns excess money checking duplicate partner profile for a SG profile deposit"() {
        given:
            Long depositorProfileId = 10L

        and:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, true), // 4000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.USD, true, true) // 1000 SGD
            ]
            def balanceValues2 = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, true, true), // 2000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(0), SiteCurrency.USD, true, true) // 0 SGD
            ]
            def balanceValues3 = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, true), // 4000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(0), SiteCurrency.USD, true, true) // 0 SGD
            ]

            balanceClient.getProfileBalances(10L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues
            balanceClient.getProfileBalances(30L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues2
            balanceClient.getProfileBalances(50L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues3

        and:
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(4)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.25)

        when:
            Optional<ExcessMoney> result = excessMoneyConditionService.getExcessMoney(depositorProfileId, SiteCurrency.EUR)

        then:
            1 * profileClient.getProfileById(depositorProfileId) >> ProfileFactory.aProfileWithProperties([id: depositorProfileId, country: Country.SG])
            1 * profileClient.getDuplicatesForProfile(depositorProfileId) >> List.of(
                ProfileFactory.aProfileWithProperties([id: 50L, country: Country.SG, creatorClientId: "tigerbrokers-cards"]),
                ProfileFactory.aProfileWithProperties([id: 30L, country: Country.SG])
            )

            result.get().getProfile().getId() == 10L
            result.get().getExcessAmount().getCurrency() == SiteCurrency.EUR
            result.get().getExcessAmount().getValue() == 1000
            result.get().getTriggeredRule() != null
    }

    @Unroll
    def "excess money condition service return the excess money for Singapore profiles with an excess of money"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(6000), SiteCurrency.EUR, true, true), // 4500 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.USD, true, true) // 2000 SGD
            ]

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                10L,
                SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            2 * profileClient.getDuplicatesForProfile(*_) >> List.of()

        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(1200) // 1500 SGD over limit * 0.2 = 300 SGD
    }

    def "excess money condition service return the excess money for Singapore profiles with an excess of money - duplicate WP profiles present - split limit feature enabled #featureEnabled"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(eurBalance), SiteCurrency.EUR, true, true), // 16500 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(usdBalance), SiteCurrency.USD, true, true) // 2000 SGD
            ]
            def balanceValues1 = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, true), // 4000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(0), SiteCurrency.USD, true, true) // 0 SGD
            ]

            balanceClient.getProfileBalances(10L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues
            balanceClient.getProfileBalances(50L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues1

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
            featureServiceClient.assignForUser(SingaporeDynamicLimitAmountProvider.SPLIT_LIMITS_FEATURE, 10L) >> featureEnabled
            profileClient.getDuplicatesForProfile(10L) >> List.of(
                ProfileFactory.aProfileWithProperties([id: 50L, country: Country.SG, creatorClientId: "tigerbrokers-cards"]),
            )
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                10L,
                SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            2 * profileClient.getDuplicatesForProfile(*_) >> List.of(
                ProfileFactory.aProfileWithProperties([id: 50L, country: Country.SG, creatorClientId: "tigerbrokers-cards"]),
            )
        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(excess) // 3500 SGD over limit * 0.2 = 700 EUR
        where:
            featureEnabled | eurBalance | usdBalance | excess
            true           | 5500       | 1000       | 700
            false          | 1500       | 1000       | 300
    }

    def "excess money condition service return the excess money for TigerBroker profiles with an excess of money - duplicate WP profiles present - split limit feature enabled #featureEnabled"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(eurBalance), SiteCurrency.EUR, true, true), // 4500 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(usdBalance), SiteCurrency.USD, true, true) // 2000 SGD
            ]

            def balanceValues1 = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.EUR, true, true), // 12000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(0), SiteCurrency.USD, true, true) // 0 SGD
            ]

            balanceClient.getProfileBalances(50L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues
            balanceClient.getProfileBalances(10L, BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()) >> balanceValues1

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
            featureServiceClient.assignForUser(SingaporeDynamicLimitAmountProvider.SPLIT_LIMITS_FEATURE, 50L) >> featureEnabled
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                50L,
                SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(50L) >> ProfileFactory.aProfileWithProperties([id: 50L, country: Country.SG, creatorClientId: "tigerbrokers-cards"])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(excess) // 1500 SGD over limit * 0.2 = 300 EUR
        where:
            featureEnabled | eurBalance | usdBalance | excess
            true           | 1500       | 1000       | 300
            false          | 1500       | 1000       | 300
    }

    def "excess money condition service return empty for profiles without a cash balance"() {
        given:
            balanceClient.getProfileBalances(*_) >> []
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(10L, SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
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
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                10L,
                SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * profileClient.getDuplicatesForProfile(*_) >> List.of()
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
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2000), SiteCurrency.EUR, true, true), // 1500 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.USD, true, true), // 2000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(12000), SiteCurrency.SGD, true, false), // 3000 SGD
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.SGD, true, false, true), // 3000 SGD
            ]

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                10L,
                SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            2 * profileClient.getDuplicatesForProfile(*_) >> List.of()
        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(1200) // 6500 SGD - 5000 SGD (limit) = 1500 SGD * 0.2 =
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
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                10L,
                SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10L) >> ProfileFactory.aProfileWithProperties([id: 10L, country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * profileClient.getDuplicatesForProfile(*_) >> List.of()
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
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                10L,
                SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10) >> ProfileFactory.aProfileWithProperties([country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * profileClient.getDuplicatesForProfile(*_) >> List.of()
        and:
            excessMoney.isEmpty()
    }

    def "excess money condition service doesn't check limit for non-Singapore profiles"() {
        given:
            profileClient.getProfileById(10) >> ProfileFactory.aProfileWithProperties([country: Country.GB])
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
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
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                10L,
                SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10) >> ProfileFactory.aProfileWithProperties([country: Country.SG])
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
            1 * profileClient.getDuplicatesForProfile(*_) >> List.of()
        and:
            excessMoney.isEmpty()
    }

    def "excess money condition service return the excess money + triggered rule for Malaysian profiles with an excess of money"() {
        given:
            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.EUR, true, true), // ~ 15000 RM
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2500), SiteCurrency.USD, true, true) // ~ 10000 RM
            ]

            def profileId = 10L
            def profile = ProfileFactory.aProfileWithProperties([country: Country.MY])
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                profileId,
                SiteCurrency.EUR).get()

        then:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(1000)  // 3000EUR + 2500USD - 20_000RM(limit) = 5k RM = 1000 EUR
            excessMoney.triggeredRule.limitCurrency == SiteCurrency.MYR
            excessMoney.triggeredRule.getLimitAmount(profile) == 20_000

        and:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * balanceClient.getProfileBalances(*_) >> balanceValues

        and:
            _ * rateClient.getRate(SiteCurrency.USD, SiteCurrency.MYR) >> new SimpleRateImpl(4)
            _ * rateClient.getRate(SiteCurrency.EUR, SiteCurrency.MYR) >> new SimpleRateImpl(5)
            _ * rateClient.getRate(SiteCurrency.MYR, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
    }

    def "isApplicable"() {
        when:
            boolean result = excessMoneyConditionService.isApplicable(ProfileFactory.aProfileWithProperties([country: profileCountry]), inputCountry)

        then:
            result == expected

        where:
            profileCountry | inputCountry || expected
            Country.SG     | Country.SG   || true
            Country.MY     | Country.MY   || true

    }

    def "getTotalAvailableFundsInCurrency"() {
        when:
            Optional<MoneyValue> result = excessMoneyConditionService.getTotalAvailableFundsInCurrency(1L, SiteCurrency.SGD)
        then:
            result == expected
        and:
            balanceClient.getAvailableFunds(1L, _ as GetAvailableFundsQuery) >> balanceResponse
        where:
            balanceResponse             || expected
            getAvailableFundsResponse() || Optional.of(getAvailableFundsResponse().amount)
            null                        || Optional.empty()

    }

    private static AvailableFundsResponse getAvailableFundsResponse() {
        return new AvailableFundsResponse(new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), List.of())
    }
}
