package com.transferwise.autotransfer.transferestimates.transferstatechange.jpn

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient
import com.transferwise.transfer.api.TransferStateChangeEvent
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class JpnType1ReceivedTransferStateChangeEventProcessorIntTest extends BaseIntegrationSpec {

    @Autowired
    JpnType1ReceivedTransferStateChangeEventProcessor jpnType1ReceivedTransferChangeEventProcessor;

    @Autowired
    DeliveryEstimatorClient deliveryEstimatorClient

    final long PROFILE_ID = 100
    final long TRANSFER_ID = 1

    def "handles Jpn Type 1 transfers with received state"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID)
            doReturn(JpnType1Service.LIVE).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));
        when:
            var result = jpnType1ReceivedTransferChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:
            assert result
    }

    @Unroll
    def "check if processor handles Jpn Type 1 transfers with received state with different combination of system options"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID)
            doReturn(type1RolloutState).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE), eq(""));
        when:
            var result = jpnType1ReceivedTransferChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:
            assert expectedResult == result
        where:
            type1RolloutState           | expectedResult
            ""                     | false
            JpnType1Service.SHADOW | true
            JpnType1Service.LIVE   | true
    }
}
