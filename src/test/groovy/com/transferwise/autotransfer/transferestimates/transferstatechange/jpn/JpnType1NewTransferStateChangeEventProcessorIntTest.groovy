package com.transferwise.autotransfer.transferestimates.transferstatechange.jpn

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.TransferStateChangeEvent
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute
import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithoutAttributes
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class JpnType1NewTransferStateChangeEventProcessorIntTest extends BaseIntegrationSpec {

    @Autowired
    JpnType1NewTransferStateChangeEventProcessor jpnType1NewTransferStateChangeEventProcessor

    @Autowired
    ISystemOptionService systemOptionService

    long PROFILE_ID = 10
    long TRANSFER_ID = 120

    @Unroll
    def "handles Jpn Type 1 transfers with NEW state based on rollout percentage"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RequestStateName.NEW,
                licenseTypeAttributeValue);
            doReturn(type1RolloutState).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));
        when:
            var result = jpnType1NewTransferStateChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:
            assert shouldBeProcessed == result
        where:
            type1RolloutState      | licenseTypeAttributeValue        | shouldBeProcessed
            ""                     | TransferAttributeValue.JP_TYPE_1 | false
            JpnType1Service.LIVE   | TransferAttributeValue.JP_TYPE_1 | true
            JpnType1Service.SHADOW | TransferAttributeValue.JP_TYPE_1 | true
            JpnType1Service.LIVE   | TransferAttributeValue.JP_TYPE_2 | false
            JpnType1Service.SHADOW | TransferAttributeValue.JP_TYPE_2 | true
            JpnType1Service.LIVE   | null                             | false
            JpnType1Service.SHADOW | null                             | false
    }

    def "should not handle non Jpn transfers with NEW state even if completely rolled out"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithoutAttributes(PROFILE_ID, TRANSFER_ID, RequestStateName.NEW);
            doReturn(JpnType1Service.LIVE).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));
        when:
            var result = jpnType1NewTransferStateChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:
            assert !result
    }
}
