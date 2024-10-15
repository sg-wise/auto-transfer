package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.query.GetAvailableFundsQuery
import com.wise.balance.interfaces.response.AvailableFundsResponse
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.InvestmentStateValue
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
            SiteCurrency sgd = SiteCurrency.SGD
            BalancesQuery balancesQuery = BalancesQuery.builder()
                .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
            GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
                .currency(sgd)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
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
            MoneyValue investedMoneyValue = new MoneyValue(BigDecimal.valueOf(21000), SiteCurrency.SGD)
            MoneyValue nonInvestedMoneyValue = new MoneyValue(BigDecimal.valueOf(46000), SiteCurrency.SGD)
            AvailableFundsResponse availableFunds = investmentState == "INVESTED" ? getAvailableFundsResponse(investedMoneyValue) : getAvailableFundsResponse(nonInvestedMoneyValue)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(valueList).when(balanceClient).getProfileBalances(profileId, balancesQuery)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
            doReturn(useAvailableFunds).when(featureServiceClient).assignForProfile("use_available_funds_endpoint", profileId)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            moneyHeld.get().limitAmount().getValue() == limitAmount
            moneyHeld.get().limitAmount().getCurrency() == limitCurrency
            moneyHeld.get().moneyHeldInCash().get().getValue() == moneyHeldInCashInLimitCurrency
        where:
            useAvailableFunds | investmentState || limitAmount | limitCurrency    | moneyHeldInCashInLimitCurrency
            false             | "INVESTED"      || 20000       | SiteCurrency.SGD | 21000
            false             | "NOT_INVESTED"  || 20000       | SiteCurrency.SGD | 46000
            true              | "INVESTED"      || 20000       | SiteCurrency.SGD | 21000
            true              | "NOT_INVESTED"  || 20000       | SiteCurrency.SGD | 46000
    }

    def "[getMoneyHeld] returns correct moneyHeldInCash and limit when includeMoneyHeldInCash is true using availableFunds"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("SGP")
                .build()
            GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
                .currency(SiteCurrency.SGD)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
            AvailableFundsResponse availableFunds = availableFundsResponseWithReserveAmount()
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
            doReturn(true).when(featureServiceClient).assignForProfile("use_available_funds_endpoint", profileId)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            moneyHeld.get().limitAmount().getValue() == 20000
            moneyHeld.get().limitAmount().getCurrency() == SiteCurrency.SGD
            moneyHeld.get().moneyHeldInCash().get().getValue() == availableFunds.amount.value
    }

    def "[getMoneyHeld] returns correct zero moneyHeldInCash and limit availableFunds returns null"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("SGP")
                .build()
            GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
                .currency(SiteCurrency.SGD)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(null).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
            doReturn(true).when(featureServiceClient).assignForProfile("use_available_funds_endpoint", profileId)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            moneyHeld.get().limitAmount().getValue() == 20000
            moneyHeld.get().limitAmount().getCurrency() == SiteCurrency.SGD
            moneyHeld.get().moneyHeldInCash().get().getValue() == BigDecimal.ZERO
    }

    @Unroll
    def "[getMoneyHeld] returns correct moneyHeldInCash and limit when includeMoneyHeldInCash is false"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("SGP")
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
            doReturn(profile).when(profileClient).getProfileById(profileId)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, false)
        then:
            moneyHeld.get().limitAmount().getValue() == limitAmount
            moneyHeld.get().limitAmount().getCurrency() == limitCurrency
            moneyHeld.get().moneyHeldInCash() == Optional.empty()
        where:
            investmentState || limitAmount | limitCurrency
            "INVESTED"      || 20000       | SiteCurrency.SGD
            "NOT_INVESTED"  || 20000       | SiteCurrency.SGD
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
            GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
                .currency(sgd)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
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
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(valueList).when(balanceClient).getProfileBalances(profileId, query)
            AvailableFundsResponse availableFunds = getAvailableFundsResponse(hkdNonInvestedAmount)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
            doReturn(false).when(featureServiceClient).assignForProfile("use_available_funds_endpoint", profileId)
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
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(valueList).when(balanceClient).getProfileBalances(profileId, query)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            !moneyHeld.isPresent()
    }

    private static AvailableFundsResponse getAvailableFundsResponse(MoneyValue amount) {
        return new AvailableFundsResponse(amount, new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD), amount, List.of())
    }

    private static AvailableFundsResponse availableFundsResponseWithReserveAmount() {
        return new AvailableFundsResponse(new MoneyValue(BigDecimal.valueOf(20), SiteCurrency.SGD), new MoneyValue(BigDecimal.ONE, SiteCurrency.SGD), new MoneyValue(BigDecimal.valueOf(19), SiteCurrency.SGD), List.of())
    }
}
