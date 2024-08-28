package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v4.BalanceValue
import spock.lang.Unroll
import static org.mockito.Mockito.doReturn

class GetMoneyHeldIntSpec extends BaseIntegrationSpec {

    @Unroll
    def "[getMoneyHeld] returns correct moneyHeldInCash and limit when includeMoneyHeldInCash is true"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("SGP")
                .build()
            BalancesQuery query = BalancesQuery.builder()
                .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            MoneyValue sgdAmount = new MoneyValue(BigDecimal.valueOf(25000L), SiteCurrency.SGD)
            BalanceValue sgdBalance = new BalanceValue()
            sgdBalance.setCurrency(sgd)
            sgdBalance.setAmount(sgdAmount)
            sgdBalance.setInvestmentState(investmentState)
            SiteCurrency hkd = SiteCurrency.HKD
            MoneyValue hkdNonInvestedAmount = new MoneyValue(BigDecimal.valueOf(21000), SiteCurrency.HKD)
            BalanceValue hkdNonIvestedBalance = new BalanceValue()
            hkdNonIvestedBalance.setCurrency(hkd)
            hkdNonIvestedBalance.setAmount(hkdNonInvestedAmount)
            hkdNonIvestedBalance.setInvestmentState("NOT_INVESTED")
            List<BalanceValue> valueList = List.of(sgdBalance, hkdNonIvestedBalance)
            doReturn(featureEnabled).when(featureServiceClient).assignForProfile(SingaporeDynamicLimitAmountProvider.INCREASE_LIMITS_FEATURE, profileId)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(valueList).when(balanceClient).getProfileBalances(profileId, query)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            moneyHeld.get().limitAmount().getValue() == limitAmount
            moneyHeld.get().limitAmount().getCurrency() == limitCurrency
            moneyHeld.get().moneyHeldInCash().get().getValue() == moneyHeldInCashInLimitCurrency
        where:
            featureEnabled | investmentState || limitAmount | limitCurrency    | moneyHeldInCashInLimitCurrency
            true           | "INVESTED"      || 20000       | SiteCurrency.SGD | 21000
            true           | "NOT_INVESTED"  || 20000       | SiteCurrency.SGD | 46000
            false          | "INVESTED"      || 5000        | SiteCurrency.SGD | 21000
            false          | "NOT_INVESTED"  || 5000        | SiteCurrency.SGD | 46000
    }

    @Unroll
    def "[getMoneyHeld] returns correct moneyHeldInCash and limit when includeMoneyHeldInCash is false"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("SGP")
                .build()
            BalancesQuery query = BalancesQuery.builder()
                .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            MoneyValue sgdAmount = new MoneyValue(BigDecimal.valueOf(25000L), SiteCurrency.SGD)
            BalanceValue sgdBalance = new BalanceValue()
            sgdBalance.setCurrency(sgd)
            sgdBalance.setAmount(sgdAmount)
            sgdBalance.setInvestmentState(investmentState)
            SiteCurrency hkd = SiteCurrency.HKD
            MoneyValue hkdNonInvestedAmount = new MoneyValue(BigDecimal.valueOf(21000), SiteCurrency.HKD)
            BalanceValue hkdNonIvestedBalance = new BalanceValue()
            hkdNonIvestedBalance.setCurrency(hkd)
            hkdNonIvestedBalance.setAmount(hkdNonInvestedAmount)
            hkdNonIvestedBalance.setInvestmentState("NOT_INVESTED")
            List<BalanceValue> valueList = List.of(sgdBalance, hkdNonIvestedBalance)
            doReturn(featureEnabled).when(featureServiceClient).assignForProfile(SingaporeDynamicLimitAmountProvider.INCREASE_LIMITS_FEATURE, profileId)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(valueList).when(balanceClient).getProfileBalances(profileId, query)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, false)
        then:
            moneyHeld.get().limitAmount().getValue() == limitAmount
            moneyHeld.get().limitAmount().getCurrency() == limitCurrency
            moneyHeld.get().moneyHeldInCash() == Optional.empty()
        where:
            featureEnabled | investmentState || limitAmount | limitCurrency
            true           | "INVESTED"      || 20000       | SiteCurrency.SGD
            true           | "NOT_INVESTED"  || 20000       | SiteCurrency.SGD
            false          | "INVESTED"      || 5000        | SiteCurrency.SGD
            false          | "NOT_INVESTED"  || 5000        | SiteCurrency.SGD
    }

    def "[getMoneyHeld] returns correctly when no limit is breached"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("SGP")
                .build()
            BalancesQuery query = BalancesQuery.builder()
                .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            MoneyValue sgdInvestedAmount = new MoneyValue(BigDecimal.valueOf(10000L), SiteCurrency.SGD)
            BalanceValue sgdInvestedBalance = new BalanceValue()
            sgdInvestedBalance.setCurrency(sgd)
            sgdInvestedBalance.setAmount(sgdInvestedAmount)
            sgdInvestedBalance.setInvestmentState("INVESTED")
            SiteCurrency hkd = SiteCurrency.HKD
            MoneyValue hkdNonInvestedAmount = new MoneyValue(BigDecimal.valueOf(10000), SiteCurrency.HKD)
            BalanceValue hkdNonIvestedBalance = new BalanceValue()
            hkdNonIvestedBalance.setCurrency(hkd)
            hkdNonIvestedBalance.setAmount(hkdNonInvestedAmount)
            hkdNonIvestedBalance.setInvestmentState("NOT_INVESTED")
            List<BalanceValue> valueList = List.of(sgdInvestedBalance, hkdNonIvestedBalance)
            doReturn(true).when(featureServiceClient).assignForProfile(SingaporeDynamicLimitAmountProvider.INCREASE_LIMITS_FEATURE, profileId)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(valueList).when(balanceClient).getProfileBalances(profileId, query)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            moneyHeld.get().limitAmount().getValue() == 20000
            moneyHeld.get().limitAmount().getCurrency() == SiteCurrency.SGD
            moneyHeld.get().moneyHeldInCash().get().getValue() == 10000
    }

    def "[getMoneyHeld] returns correctly when no limit is applicable"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("USA")
                .build()
            BalancesQuery query = BalancesQuery.builder()
                .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            MoneyValue sgdInvestedAmount = new MoneyValue(BigDecimal.valueOf(10000L), SiteCurrency.SGD)
            BalanceValue sgdInvestedBalance = new BalanceValue()
            sgdInvestedBalance.setCurrency(sgd)
            sgdInvestedBalance.setAmount(sgdInvestedAmount)
            sgdInvestedBalance.setInvestmentState("INVESTED")
            SiteCurrency hkd = SiteCurrency.HKD
            MoneyValue hkdNonInvestedAmount = new MoneyValue(BigDecimal.valueOf(250000), SiteCurrency.HKD)
            BalanceValue hkdNonIvestedBalance = new BalanceValue()
            hkdNonIvestedBalance.setCurrency(hkd)
            hkdNonIvestedBalance.setAmount(hkdNonInvestedAmount)
            hkdNonIvestedBalance.setInvestmentState("NOT_INVESTED")
            List<BalanceValue> valueList = List.of(sgdInvestedBalance, hkdNonIvestedBalance)
            doReturn(true).when(featureServiceClient).assignForProfile(SingaporeDynamicLimitAmountProvider.INCREASE_LIMITS_FEATURE, profileId)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(valueList).when(balanceClient).getProfileBalances(profileId, query)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            !moneyHeld.isPresent()
    }
}
