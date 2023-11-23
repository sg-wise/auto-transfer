package com.transferwise.autotransfer.util

import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.vo.ChannelValue
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.factory.TransferFactory.*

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

    @Unroll
    def "transferContainsAttribute returns the correct value"() {
        when:
            def transfer = aTransfer("quote-1", SiteCurrency.GBP.name(), SiteCurrency.USD.name(), 1L, transferAttributes)
            def result = BorderlessDepositUtil.transferContainsAttribute(transfer, transferAttributesToLookFor)
        then:
            result == expectedResult
        where:
            transferAttributes                                                                  | transferAttributesToLookFor      || expectedResult
            Set.of(featureChargeTransferAttribute())                                            | featureChargeTransferAttribute() || true
            Set.of(balanceDepositTransferAttribute())                                           | featureChargeTransferAttribute() || false
            Set.of(aTransferAttribute("something", "random"), featureChargeTransferAttribute()) | featureChargeTransferAttribute() || true
            Collections.emptySet()                                                              | featureChargeTransferAttribute() || false
            null                                                                                | featureChargeTransferAttribute() || false
    }
}
