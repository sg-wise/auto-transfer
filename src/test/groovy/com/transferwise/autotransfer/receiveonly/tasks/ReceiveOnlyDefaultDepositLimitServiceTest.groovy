package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.fx.payment.SiteCurrency
import ee.tw.rate.core.SimpleRateClient
import ee.tw.rate.core.impl.ImmutableSimpleRate
import spock.lang.Specification
import spock.lang.Unroll

class ReceiveOnlyDefaultDepositLimitServiceTest extends Specification {

    SimpleRateClient simpleRateClient = Mock()
    ISystemOptionService systemOptionService = Mock()
    ReceiveOnlyDefaultDepositLimitService depositLimitService

    def setup() {
        depositLimitService = new ReceiveOnlyDefaultDepositLimitService(simpleRateClient, systemOptionService)
    }

    @Unroll
    def "Happy cases for #currency"() {
        given:
            simpleRateClient.getRate(currency, SiteCurrency.USD) >> new ImmutableSimpleRate(currency, SiteCurrency.USD, rate, 0)
            systemOptionService.getDoubleValue(ReceiveOnlyDefaultDepositLimitService.RECEIVE_ONLY_USD_MIN_LIMIT, _) >> 5.0
            systemOptionService.getDoubleValue(ReceiveOnlyDefaultDepositLimitService.RECEIVE_ONLY_USD_MAX_LIMIT, _) >> 1000.0

        when:
            def min = depositLimitService.getMinAmountLimit(currency)
            def max = depositLimitService.getMaxAmountLimit(currency)

        then:
            min.isPresent()
            min.get() == expectedMin

            max.isPresent()
            max.get() == expectedMax

        where:
            currency         | rate   || expectedMin | expectedMax
            SiteCurrency.GBP | 1.3    || 5.0         | 500.0
            SiteCurrency.HUF | 0.0028 || 2000.0      | 300000.0
    }

    @Unroll
    def "Get min for blacklisted currency - #currency"() {
        when:
            depositLimitService.getMinAmountLimit(currency)

        then:
            thrown(IllegalArgumentException)

        where:
            currency << ReceiveOnlyDefaultDepositLimitService.BLACKLISTED_CCY_LIST
    }

    @Unroll
    def "Get max for blacklisted currency - #currency"() {
        when:
            depositLimitService.getMaxAmountLimit(currency)

        then:
            thrown(IllegalArgumentException)

        where:
            currency << ReceiveOnlyDefaultDepositLimitService.BLACKLISTED_CCY_LIST
    }

    def "Unsupported currency"() {
        when:
            def currency = SiteCurrency.CNY
            def min = depositLimitService.getMinAmountLimit(currency)
            def max = depositLimitService.getMaxAmountLimit(currency)

        then:
            min.isEmpty()
            max.isEmpty()
    }

}
