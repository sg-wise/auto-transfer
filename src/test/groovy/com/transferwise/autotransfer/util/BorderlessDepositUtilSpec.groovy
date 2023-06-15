package com.transferwise.autotransfer.util


import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.vo.ChannelValue
import spock.lang.Specification
import spock.lang.Unroll

class BorderlessDepositUtilSpec extends Specification {

    @Unroll
    def "getTransferIdFromDepositEvent works"() {
        given:
            def depositEvent = new DepositEvent([channel: depositChannel])
        expect:
            expectedResult == BorderlessDepositUtil.getTransferIdFromDepositEvent(depositEvent)
        where:
            depositChannel                             || expectedResult
            new ChannelValue("TRANSFER", "1234")       || Optional.of(1234L)
            new ChannelValue("SOMETHING_ELSE", "1234") || Optional.empty()
            new ChannelValue("SOMETHING_ELSE", "")     || Optional.empty()
    }

    @Unroll
    def "isAllowedForMicroDeposit returns the correct response"() {
        when:
            def result = BorderlessDepositUtil.isAllowedForMicroDeposit(currency, amount)
        then:
            result == expectedResult
        where:
            currency | amount || expectedResult
            "USD"    | 1.0    || false
            "USD"    | 0.4    || true
            "GBP"    | 1.0    || false
            "GBP"    | 0.4    || true
            "EUR"    | 1.0    || false
            "EUR"    | 0.4    || true
            "CAD"    | 1.0    || false
            "CAD"    | 0.4    || true
            "AUD"    | 1.0    || false
            "AUD"    | 0.4    || true
    }
}
