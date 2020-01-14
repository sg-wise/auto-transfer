package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.utils.SimpleRateImpl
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
    }

    def "excess money condition service return the excess money for Singapore profiles with an excess of money"() {
        given:
            excessMoneyConditionService.profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            excessMoneyConditionService.rateClient.getRate(*_) >> new SimpleRateImpl(1.0)
        when:
            MoneyValue excessMoney = excessMoneyConditionService.getSingaporeExcessMoney(
                10L,
                SiteCurrency.EUR,
                [ new MoneyValue(BigDecimal.valueOf(4000), SiteCurrency.EUR),
                  new MoneyValue(BigDecimal.valueOf(3000), SiteCurrency.USD) ])

        then:
            excessMoney.currency == SiteCurrency.EUR
            excessMoney.value == BigDecimal.valueOf(2000)
    }

    def "excess money condition service return zero for Singapore profiles without an excess of money"() {
        given:
            excessMoneyConditionService.profileClient.getProfileById(10) >> getPersonalProfile(Country.SG)
            excessMoneyConditionService.rateClient.getRate(*_) >> new SimpleRateImpl(1.0)
        when:
            MoneyValue excessMoney = excessMoneyConditionService.getSingaporeExcessMoney(
                10L,
                SiteCurrency.EUR,
                [ new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR),
                  new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD) ])

        then:
            excessMoney.value == BigDecimal.ZERO
    }

    def "excess money condition service return zero for non-Singapore profiles"() {
        given:
            excessMoneyConditionService.profileClient.getProfileById(10) >> getPersonalProfile(Country.GB)
        when:
            MoneyValue excessMoney = excessMoneyConditionService.getSingaporeExcessMoney(
                10L,
                SiteCurrency.EUR,
                [ new MoneyValue(BigDecimal.valueOf(4000), SiteCurrency.EUR),
                  new MoneyValue(BigDecimal.valueOf(3000), SiteCurrency.USD) ])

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
}
