package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import ee.tw.rate.core.SimpleRateClient
import spock.lang.Specification

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForMalaysia
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForJapan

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
                        getDefaultTestRuleForMalaysia(),
                        getDefaultTestRuleForJapan(),
                ]
        )
    }

    def "excess money condition service return the excess money for Singapore profiles with an excess of money"() {
        given:
            def balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.EUR, true, true), // 4500 SGD
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, true) // 2000 SGD
            ]

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(300) // 1500 SGD over limit * 0.2 = 300 SGD
    }

    def "excess money condition service return empty for profiles without a cash balance"() {
        given:
            balanceClient.getProfileBalances(*_) >> []
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(10L, SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
        and:
            excessMoney.isEmpty()
        and:
            noExceptionThrown()
    }

    def "excess money condition service return empty for Singapore profiles without an excess of money"() {
        given:
            def balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, true), // 3000 SGD
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, true) // 2000 SGD
            ]

            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR)
        then:
            1 * profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
        and:
            excessMoney.isEmpty()
    }

    def "excess money condition service return excess money for Singapore profiles with an excess of money including jars"() {
        given:
            def balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, true, true), // 1500 SGD
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, true), // 2000 SGD
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.SGD, true, false), // 3000 SGD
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
            1 * profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(300) // 6500 SGD - 5000 SGD (limit) = 1500 SGD * 0.2 =
    }

    def "excess money condition service return null for Singapore profiles with only jars balances under limit"() {
        given:
            def balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.EUR, true, false), // 1500 SGD (Jars)
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.USD, true, false), // 2000 SGD (Jars)
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.SGD, true, false) // 1500 SGD (Jars)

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
            1 * profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
        and:
            excessMoney.isEmpty()
    }

    def "excess money condition service return excess money for Singapore profiles with only jars balances over limit"() {
        given:
            // All balances are jars.
            def balanceValues = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR, true, false), // 3000 SGD (Jars)
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500), SiteCurrency.USD, true, false), // 1000 SGD (Jars)
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.SGD, true, false) // 1500 SGD (Jars)
            ]

            rateClient.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> new SimpleRateImpl(2)
            rateClient.getRate(SiteCurrency.EUR, SiteCurrency.SGD) >> new SimpleRateImpl(3)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> new SimpleRateImpl(1)
            rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR).get()
        then:
            1 * profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
        and:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(100) // 5500 SGD - 5000 SGD (limit) = 500 SGD * 0.2 = 100 SGD
    }

    def "excess money condition service doesn't check limit for non-Singapore profiles"() {
        given:
            profileClient.getProfileById(10) >> getPersonalProfile(Country.GB)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR)
        then:
            0 * balanceClient.getProfileBalances(*_)
        and:
            !excessMoney.isPresent()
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
            1 * profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            1 * balanceClient.getProfileBalances(*_) >> balanceValues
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
            1 * balanceClient.getProfileBalances(*_) >> balanceValues

        and:
            _ * rateClient.getRate(SiteCurrency.USD, SiteCurrency.MYR) >> new SimpleRateImpl(4)
            _ * rateClient.getRate(SiteCurrency.EUR, SiteCurrency.MYR) >> new SimpleRateImpl(5)
            _ * rateClient.getRate(SiteCurrency.MYR, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)
    }

    def "isApplicable"() {
        when:
            boolean result = excessMoneyConditionService.isApplicable(getPersonalProfile(profileCountry), inputCountry)

        then:
            result == expected

        where:
            profileCountry | inputCountry || expected
            Country.SG     | Country.SG   || true
            Country.MY     | Country.MY   || true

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
}
