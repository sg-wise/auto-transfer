package com.transferwise.autotransfer.config

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.query.GetAvailableFundsQuery
import com.wise.balance.interfaces.response.AvailableFundsResponse
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.InvestmentStateValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.OwnershipValue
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
                .withCountryIso3Code("sgp")
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
                .currency(sgd)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .ownerships(List.of(OwnershipValue.OWNER))
                .build()
            MoneyValue investedMoneyValue = new MoneyValue(BigDecimal.valueOf(21000), SiteCurrency.SGD)
            MoneyValue nonInvestedMoneyValue = new MoneyValue(BigDecimal.valueOf(46000), SiteCurrency.SGD)
            AvailableFundsResponse availableFunds = investmentState == "INVESTED" ? getAvailableFundsResponse(investedMoneyValue) : getAvailableFundsResponse(nonInvestedMoneyValue)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
            mockSingaporeLimitProviderResponse(profile)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            moneyHeld.get().limitAmount().getValue() == limitAmount
            moneyHeld.get().limitAmount().getCurrency() == limitCurrency
            moneyHeld.get().moneyHeldInCash().get().getValue() == moneyHeldInCashInLimitCurrency
        where:
            investmentState || limitAmount | limitCurrency    | moneyHeldInCashInLimitCurrency
            "INVESTED"      || 20000       | SiteCurrency.SGD | 21000
            "NOT_INVESTED"  || 20000       | SiteCurrency.SGD | 46000
    }

    def "[getMoneyHeld] returns correct moneyHeldInCash and limit when includeMoneyHeldInCash is true using availableFunds"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("sgp")
                .build()
            GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
                .currency(SiteCurrency.SGD)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .ownerships(List.of(OwnershipValue.OWNER))
                .build()
            AvailableFundsResponse availableFunds = availableFundsResponseWithReserveAmount()
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)

            mockSingaporeLimitProviderResponse(profile)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            moneyHeld.get().limitAmount().getValue() == 20000
            moneyHeld.get().limitAmount().getCurrency() == SiteCurrency.SGD
            moneyHeld.get().moneyHeldInCash().get().getValue() == availableFunds.amount.value
    }

    @Unroll
    def "[getMoneyHeld] returns correct moneyHeldInCash and limit when includeMoneyHeldInCash is false"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("sgp")
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            MoneyValue sgdAmount = new MoneyValue(BigDecimal.valueOf(220000L), SiteCurrency.SGD)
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
                .withCountryIso3Code("sgp")
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
                .currency(sgd)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .ownerships(List.of(OwnershipValue.OWNER))
                .build()
            MoneyValue amount = new MoneyValue(BigDecimal.valueOf(4900), SiteCurrency.HKD)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            AvailableFundsResponse availableFunds = getAvailableFundsResponse(amount)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(200L, true)
        then:
            moneyHeld.get().limitAmount().getValue() == 20000
            moneyHeld.get().limitAmount().getCurrency() == SiteCurrency.SGD
            moneyHeld.get().moneyHeldInCash().get().getValue() == 4900
    }

    def "[getMoneyHeld] returns correctly when no limit is applicable"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("usa")
                .build()
            doReturn(profile).when(profileClient).getProfileById(profileId)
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

    def "[getMoneyHeld] returns correct remaining money limit and deposit limit"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("sgp")
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            GetAvailableFundsQuery query = GetAvailableFundsQuery.builder()
                .currency(sgd)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .ownerships(List.of(OwnershipValue.OWNER))
                .build()
            MoneyValue sgdAmount = new MoneyValue(BigDecimal.valueOf(5000), sgd)
            AvailableFundsResponse availableFunds = getAvailableFundsResponse(sgdAmount)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, query)
        when:
            def depositLimit = getMoneyHeld.getRemainingMoney(200L, null)
        then:
            depositLimit.isPresent()
            depositLimit.get().limitAmount().value == 20000
            depositLimit.get().limitAmount().currency == SiteCurrency.SGD
            depositLimit.get().remainingContribution().value == 15000
            depositLimit.get().remainingContribution().currency == SiteCurrency.SGD
    }

    def "[getMoneyHeld] returns correct remaining money limit and deposit limit in specified currency"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("sgp")
                .build()
            SiteCurrency usd = SiteCurrency.USD
            GetAvailableFundsQuery query = GetAvailableFundsQuery.builder()
                .currency(usd)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .ownerships(List.of(OwnershipValue.OWNER))
                .build()
            MoneyValue usdAmount = new MoneyValue(BigDecimal.valueOf(1000), usd)

            rateClient.addRate(SiteCurrency.USD, SiteCurrency.SGD, 5)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.USD, 0.2)
            AvailableFundsResponse availableFunds = getAvailableFundsResponse(usdAmount)

            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, query)
        when:
            def depositLimit = getMoneyHeld.getRemainingMoney(200L, SiteCurrency.USD)
        then:
            depositLimit.isPresent()
            depositLimit.get().limitAmount().value == 20000
            depositLimit.get().limitAmount().currency == SiteCurrency.SGD
            depositLimit.get().remainingContribution().value == 3000
            depositLimit.get().remainingContribution().currency == SiteCurrency.USD
    }

    def "[getMoneyHeld] get remaining money returns correctly when no limit is applicable"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .ofUsCustomer()
                .build()
            doReturn(profile).when(profileClient).getProfileById(profileId)
        when:
            def depositLimit = getMoneyHeld.getRemainingMoney(200L, SiteCurrency.USD)
        then:
            depositLimit.isEmpty()
    }

    def "[getMoneyHeld] get remaining money returns correctly when total cash balance is not returned"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .ofUsCustomer()
                .build()
            doReturn(profile).when(profileClient).getProfileById(profileId)
        when:
            def depositLimit = getMoneyHeld.getRemainingMoney(200L, SiteCurrency.USD)
        then:
            depositLimit.isEmpty()
    }

    def "[getMoneyHeld] returns empty when SG profile is excluded by feature flag"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("sgp")
                .build()
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(true).when(features).isEnabledForProfile("exclude-sg-divested-profiles", profileId)
            mockSingaporeLimitProviderResponse(profile)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(profileId, true)
        then:
            !moneyHeld.isPresent()
    }

    def "[getMoneyHeld] returns limit when SG profile feature flag is disabled"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso3Code("sgp")
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
                .currency(sgd)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .ownerships(List.of(OwnershipValue.OWNER))
                .build()
            MoneyValue nonInvestedMoneyValue = new MoneyValue(BigDecimal.valueOf(46000), SiteCurrency.SGD)
            AvailableFundsResponse availableFunds = getAvailableFundsResponse(nonInvestedMoneyValue)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(false).when(features).isEnabledForProfile("exclude-sg-divested-profiles", profileId)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
            mockSingaporeLimitProviderResponse(profile)
        when:
            def moneyHeld = getMoneyHeld.getMoneyHeld(profileId, true)
        then:
            moneyHeld.isPresent()
            moneyHeld.get().limitAmount().getValue() == 20000
            moneyHeld.get().limitAmount().getCurrency() == SiteCurrency.SGD
            moneyHeld.get().moneyHeldInCash().get().getValue() == 46000
    }

    private mockSingaporeLimitProviderResponse(Profile profile) {
        doReturn(BigDecimal.valueOf(20000L)).when(singaporeLimitProvider).getLimitAmount(profile)
        doReturn(BigDecimal.valueOf(20000L)).when(singaporeLimitProvider).getTargetBalanceAmountAfterExcessRefund(profile)
        doReturn(SiteCurrency.SGD).when(singaporeLimitProvider).getLimitCurrency()
    }
}
