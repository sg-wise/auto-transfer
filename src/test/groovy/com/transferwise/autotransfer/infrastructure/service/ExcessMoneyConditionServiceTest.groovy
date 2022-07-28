package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.v2.BalanceWithBankDetailsValue
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v4.BalanceValue
import ee.tw.rate.core.SimpleRateClient
import spock.lang.Specification

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForMalaysia
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore

class ExcessMoneyConditionServiceTest extends Specification {

    ExcessMoneyConditionService excessMoneyConditionService
    ProfileClient profileClient
    BalanceClient balanceClient
    SimpleRateClient rateClient
    FeatureServiceClient featureServiceClient

    def setup() {
        profileClient = Mock(ProfileClient)
        balanceClient = Mock(BalanceClient)
        rateClient = Mock(SimpleRateClient)
        featureServiceClient = Mock(FeatureServiceClient)

        excessMoneyConditionService = new ExcessMoneyConditionService(
                profileClient,
                balanceClient,
                rateClient,
                featureServiceClient,
                [
                        getDefaultTestRuleForSingapore(),
                        getDefaultTestRuleForMalaysia()
                ]
        )
    }

    def "excess money condition service return the excess money for Singapore profiles with an excess of money"() {
        given:
            List<BalanceValue> balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.EUR, true, true), // 4500 SGD
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, true) // 2000 SGD
            ]
            List<MoneyValue> balanceList = balanceValues.collect(balanceValue -> balanceValue.amount) as List<MoneyValue>

            profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
            balanceClient.getProfileBalances(*_) >> balanceValues

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR).get()
        then:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(300) // 1500 SGD over limit * 0.2 = 300 SGD
    }

    def "excess money condition service return empty for Singapore profiles without an excess of money"() {
        given:
            List<BalanceValue> balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, true), // 3000 SGD
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, true) // 2000 SGD
            ]
            List<MoneyValue> balanceList = balanceValues.collect(balanceValue -> balanceValue.amount) as List<MoneyValue>

            profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
            balanceClient.getProfileBalances(*_) >> balanceValues

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR)
        then:
            excessMoney.isEmpty()
    }

    def "excess money condition service return excess money for Singapore profiles with an excess of money including jars"() {
        given:
            List<BalanceValue> balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, true, true), // 1500 SGD
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, true), // 2000 SGD
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.SGD, true, false), // 3000 SGD
            ]
            List<MoneyValue> balanceList = balanceValues.collect(balanceValue -> balanceValue.amount) as List<MoneyValue>

            profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
            balanceClient.getProfileBalances(*_) >> balanceValues

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR).get()
        then:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(300) // 6500 SGD - 5000 SGD (limit) = 1500 SGD * 0.2 =
        and:
            1 * featureServiceClient.isEnabledForProfile("sgd_myr_include_jars_limits", 10L) >> true
    }

    def "excess money condition service return null for Singapore profiles with only jars balances under limit"() {
        given:
            List<BalanceValue> balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, true, false), // 1500 SGD (Jars)
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, false), // 2000 SGD (Jars)
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.SGD, true, false) // 1500 SGD (Jars)

            ]
            List<MoneyValue> balanceList = balanceValues.collect(balanceValue -> balanceValue.amount) as List<MoneyValue>

            profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
            balanceClient.getProfileBalances(*_) >> balanceValues

            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR)
        then:
            excessMoney.isEmpty()
        and:
            1 * featureServiceClient.isEnabledForProfile("sgd_myr_include_jars_limits", 10L) >> true
    }

    def "excess money condition service return excess money for Singapore profiles with only jars balances over limit"() {
        given:
            // All balances are jars.
            List<BalanceValue> balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, false), // 3000 SGD (Jars)
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.USD, true, false), // 1000 SGD (Jars)
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.SGD, true, false) // 1500 SGD (Jars)
            ]
            List<MoneyValue> balanceList = balanceValues.collect(balanceValue -> balanceValue.amount) as List<MoneyValue>

            profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
            balanceClient.getProfileBalances(*_) >> balanceValues

            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR).get()
        then:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(100) // 5500 SGD - 5000 SGD (limit) = 500 SGD * 0.2 = 100 SGD
        and:
            1 * featureServiceClient.isEnabledForProfile("sgd_myr_include_jars_limits", 10L) >> true
    }

    def "excess money condition service return empty for non-Singapore profiles"() {
        given:
            List<BalanceValue> balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.EUR, true, true),
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.USD, true, true)
            ]
            List<MoneyValue> balanceList = balanceValues.collect(balanceValue -> balanceValue.amount) as List<MoneyValue>

            profileClient.getProfileById(10) >> getPersonalProfile(Country.GB)
            balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
            balanceClient.getProfileBalances(*_) >> balanceValues
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR)
        then:
            !excessMoney.isPresent()
    }

    def "excess money condition service return the excess money + triggered rule for Malaysian profiles with an excess of money"() {
        given:
            List<BalanceValue> balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.EUR, true, true), // ~ 15000 RM
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2500), SiteCurrency.USD, true, true) // ~ 10000 RM

            ]
            List<MoneyValue> balanceList = balanceValues.collect(balanceValue -> balanceValue.amount) as List<MoneyValue>

            balanceClient.getProfileBalances(*_) >> balanceValues
            def profileId = 10L
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    profileId,
                    SiteCurrency.EUR).get()

        then:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(1000)  // 3000EUR + 2500USD - 20_000RM(limit) = 5k RM = 1000 EUR
            excessMoney.triggeredRule.limitCurrency == SiteCurrency.MYR
            excessMoney.triggeredRule.limitAmount == 20_000

        and:
            1 * profileClient.getProfileById(profileId) >> getPersonalProfile(Country.MY)

        and: "balance service returns held balances"
            1 * balanceClient.getActiveAccount(profileId) >>
                    getAccount(profileId, balanceList)
        and:
            _ * rateClient.getRate(SiteCurrency.USD, SiteCurrency.MYR) >> new SimpleRateImpl(4)
            _ * rateClient.getRate(SiteCurrency.EUR, SiteCurrency.MYR) >> new SimpleRateImpl(5)
            _ * rateClient.getRate(SiteCurrency.MYR, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
    }

    static Profile getPersonalProfile(Country country) {
        return PersonalProfile.builder()
                .id(10L)
                .userId(1L)
                .address(AddressFactory.anAddress(country))
                .email("jane.doe@example.com")
                .firstName("Jane")
                .lastName("Doe")
                .build()

    }

    static Optional<AccountResponse> getAccount(Long profileId, List<MoneyValue> balanceList) {
        List<BalanceWithBankDetailsValue> balances = balanceList.collect { it -> new BalanceWithBankDetailsValue(amount: new com.transferwise.balance.api.vo.MoneyValue(it.value, it.currency)) }
        return Optional.of(new AccountResponse(
                id: 1L,
                profileId: profileId,
                balances: balances))
    }
}
