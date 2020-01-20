package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.BalanceWithBankDetailsValue
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType
import ee.tw.rate.api.SimpleRateClient
import spock.lang.Specification

import java.time.LocalDateTime

class ExcessMoneyConditionServiceTest extends Specification {

    ExcessMoneyConditionService excessMoneyConditionService;

    def setup() {
        excessMoneyConditionService = new ExcessMoneyConditionService()
        excessMoneyConditionService.profileClient = Mock(FakeProfileClient)
        excessMoneyConditionService.rateClient = Mock(SimpleRateClient)
        excessMoneyConditionService.balanceClient = Mock(BalanceClient)
    }

    def "excess money condition service return the excess money for Singapore profiles with an excess of money"() {
        given:
            List<MoneyValue> balanceList = [ new MoneyValue(BigDecimal.valueOf(4000), SiteCurrency.EUR),
                                             new MoneyValue(BigDecimal.valueOf(3000), SiteCurrency.USD) ]
            excessMoneyConditionService.profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            excessMoneyConditionService.rateClient.getRate(*_) >> new SimpleRateImpl(1.0)
            excessMoneyConditionService.balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
        when:
            MoneyValue excessMoney = excessMoneyConditionService.getSingaporeExcessMoney(
                10L,
                SiteCurrency.EUR)
        then:
            excessMoney.currency == SiteCurrency.EUR
            excessMoney.value == BigDecimal.valueOf(2000)
    }

    def "excess money condition service return zero for Singapore profiles without an excess of money"() {
        given:
            List<MoneyValue> balanceList = [ new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR),
                                             new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD) ]
            excessMoneyConditionService.profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            excessMoneyConditionService.rateClient.getRate(*_) >> new SimpleRateImpl(1.0)
            excessMoneyConditionService.balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
        when:
            MoneyValue excessMoney = excessMoneyConditionService.getSingaporeExcessMoney(
                10L,
                SiteCurrency.EUR)
        then:
            excessMoney.value == BigDecimal.ZERO
    }

    def "excess money condition service return zero for non-Singapore profiles"() {
        given:
            List<MoneyValue> balanceList = [ new MoneyValue(BigDecimal.valueOf(4000), SiteCurrency.EUR),
                                             new MoneyValue(BigDecimal.valueOf(3000), SiteCurrency.USD) ]
            excessMoneyConditionService.profileClient.getProfileById(10) >> getPersonalProfile(Country.GB)
            excessMoneyConditionService.balanceClient.getActiveAccount(10) >> getAccount(10, balanceList)
        when:
            MoneyValue excessMoney = excessMoneyConditionService.getSingaporeExcessMoney(
                10L,
                SiteCurrency.EUR)
        then:
            excessMoney.value == BigDecimal.ZERO
    }

    Profile getPersonalProfile(Country country) {
        return new Profile(
                10L,
                1L,
                ProfileType.PERSONAL,
                AddressFactory.anAddress(country),
                "jane.doe@example.com",
                LocalDateTime.now(),
                LocalDateTime.now(),
                false
        )
    }

    Optional<AccountResponse> getAccount(Long profileId, List<MoneyValue> balanceList) {
        List<BalanceWithBankDetailsValue> balances = balanceList.collect { it -> new BalanceWithBankDetailsValue(amount: it) }
        return Optional.of(new AccountResponse(
                id: 1L,
                profileId: profileId,
                balances: balances))
    }
}
