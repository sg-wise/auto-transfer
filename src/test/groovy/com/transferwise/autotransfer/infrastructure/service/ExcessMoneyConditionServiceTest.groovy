package com.transferwise.autotransfer.infrastructure.service


import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.systemOption.FakeSystemOptionService
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.balance.api.vo.v2.BalanceWithBankDetailsValue
import com.transferwise.common.domain.Country
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import ee.tw.rate.api.SimpleRateClient
import spock.lang.Specification

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForMalaysia
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore

class ExcessMoneyConditionServiceTest extends Specification {

    ExcessMoneyConditionService excessMoneyConditionService
    ProfileClient profileClient
    BalanceClient balanceClient
    SimpleRateClient rateClient
    FeatureServiceClient featureServiceClient
    ISystemOptionService systemOptionService

    def setup() {
        profileClient = Mock(ProfileClient)
        balanceClient = Mock(BalanceClient)
        rateClient = Mock(SimpleRateClient)
        featureServiceClient = Mock(FeatureServiceClient)
        systemOptionService = new FakeSystemOptionService()

        excessMoneyConditionService = new ExcessMoneyConditionService(
                profileClient,
                balanceClient,
                rateClient,
                featureServiceClient,
                [
                        getDefaultTestRuleForSingapore(systemOptionService),
                        getDefaultTestRuleForMalaysia(systemOptionService)
                ]
        )
    }

    def "excess money condition service return the excess money for Singapore profiles with an excess of money"() {
        given:
            List<MoneyValue> balanceList = [new MoneyValue(BigDecimal.valueOf(4000), SiteCurrency.EUR),
                                            new MoneyValue(BigDecimal.valueOf(3000), SiteCurrency.USD)]
            profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            rateClient.getRate(*_) >> new SimpleRateImpl(1.0)
            balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR).get()
        then:
            excessMoney.excessAmount.currency == SiteCurrency.EUR
            excessMoney.excessAmount.value == BigDecimal.valueOf(2000)
    }

    def "excess money condition service return empty for Singapore profiles without an excess of money"() {
        given:
            List<MoneyValue> balanceList = [new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR),
                                            new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD)]
            profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            rateClient.getRate(*_) >> new SimpleRateImpl(1.0)
            balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR)
        then:
            !excessMoney.isPresent()
    }

    def "excess money condition service return empty for non-Singapore profiles"() {
        given:
            List<MoneyValue> balanceList = [new MoneyValue(BigDecimal.valueOf(4000), SiteCurrency.EUR),
                                            new MoneyValue(BigDecimal.valueOf(3000), SiteCurrency.USD)]
            profileClient.getProfileById(10) >> getPersonalProfile(Country.GB)
            balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
                    SiteCurrency.EUR)
        then:
            !excessMoney.isPresent()
    }

    def "excess money condition service return the excess money + triggered rule for Malaysian profiles with an excess of money when feature is assigned to profile"() {
        given:
            def profileId = 10

        when:
            def excessMoney = excessMoneyConditionService.getExcessMoney(
                    10L,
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
                    getAccount(profileId, [
                            new MoneyValue(BigDecimal.valueOf(3000), SiteCurrency.EUR),  // ~ 15000 RM
                            new MoneyValue(BigDecimal.valueOf(2500), SiteCurrency.USD)   // ~ 10000 RM
                    ])
        and:
            1 * rateClient.getRate(SiteCurrency.USD, SiteCurrency.MYR) >> new SimpleRateImpl(4)
            1 * rateClient.getRate(SiteCurrency.EUR, SiteCurrency.MYR) >> new SimpleRateImpl(5)
            1 * rateClient.getRate(SiteCurrency.MYR, SiteCurrency.EUR) >> new SimpleRateImpl(0.20)

        and:
            1 * featureServiceClient.isEnabledForProfile("myr_mys_license_profiles", profileId) >> true
    }

    def "excess money condition service returns empty for Malaysian profiles with an excess of money if profile is added to excluded profile feature"() {
        given:
            def profileId = 10

        when:
            def result = excessMoneyConditionService.getExcessMoney(10L, SiteCurrency.EUR)

        then: "exclusion feature assignment takes priority & no excess money is returned"
            !result.isPresent()

        and:
            1 * profileClient.getProfileById(profileId) >> getPersonalProfile(Country.MY)

        and: "inclusion feature is enabled for everyone"
            1 * featureServiceClient.isEnabledForProfile("myr_ltd_license_offboarding_profiles", profileId) >> true

        and: "profile is assigned to exclusion feature"
            _ * featureServiceClient.isEnabledForProfile("myr_mys_license_profiles", _) >> true

        and:
            0 * rateClient.getRate(_, _)
            0 * balanceClient.getActiveAccount(_)
    }

    Profile getPersonalProfile(Country country) {
        return PersonalProfile.builder()
                .id(10L)
                .userId(1L)
                .address(AddressFactory.anAddress(country))
                .email("jane.doe@example.com")
                .firstName("Jane")
                .lastName("Doe")
                .build();

    }

    Optional<AccountResponse> getAccount(Long profileId, List<MoneyValue> balanceList) {
        List<BalanceWithBankDetailsValue> balances = balanceList.collect { it -> new BalanceWithBankDetailsValue(amount: it) }
        return Optional.of(new AccountResponse(
                id: 1L,
                profileId: profileId,
                balances: balances))
    }
}
