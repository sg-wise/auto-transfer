package com.transferwise.autotransfer.transferestimates.service

import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service
import com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils
import com.transferwise.transfer.api.TransferStateChangeEvent
import spock.lang.Specification
import spock.lang.Unroll

class JpnType1ServiceTest extends Specification {
    private JpnType1Service jpnType1Service;

    def setup() {
        jpnType1Service = new JpnType1Service();
    }

    @Unroll
    def "validate isJpnType1 returns correct value"() {
        given:
            TransferStateChangeEvent event = TransferEstimatesUtils.aTransferStateChangeEventForType1Transfer()
            TransferStateChangeEvent eventWithoutAttribute = TransferEstimatesUtils.aTransferStateChangeEventWithoutAttributes()
        when:
            boolean result = jpnType1Service.isJpnType1Event(event);
            boolean resultEventWithoutAttribute = jpnType1Service.isJpnType1Event(eventWithoutAttribute);
        then:
            result
            !resultEventWithoutAttribute
    }

}
