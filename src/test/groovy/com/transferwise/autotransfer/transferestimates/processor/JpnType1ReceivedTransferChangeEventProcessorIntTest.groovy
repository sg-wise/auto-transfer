package com.transferwise.autotransfer.transferestimates.processor

import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.processor.transferstatechange.JpnType1ReceivedTransferChangeEventProcessor
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.baseutils.clock.ClockUtils
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient
import com.transferwise.transfer.api.TransferStateChangeEvent
import org.springframework.beans.factory.annotation.Autowired

import java.time.Clock
import java.time.ZonedDateTime

import static com.transferwise.autotransfer.transferestimates.processor.transferstatechange.JpnType1ReceivedTransferChangeEventProcessor.HANDLING_TRANSFER_ESTIMATES_FEATURE
import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventForType1Transfer
import static java.time.ZoneOffset.UTC
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class JpnType1ReceivedTransferChangeEventProcessorIntTest extends BaseIntegrationSpec {

    @Autowired
    JpnType1ReceivedTransferChangeEventProcessor jpnType1ReceivedTransferChangeEventProcessor;

    @Autowired
    FeatureServiceClient featureServiceClient;

    @Autowired
    DeliveryEstimatorClient deliveryEstimatorClient;

    final long PROFILE_ID = 100

    def setup() {
        ClockUtils.setFrom(ZonedDateTime.of(2024, 1, 1, 1, 0, 0, 0, UTC));
    }

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }

    def "handles Jpn Type 1 transfers with received state"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventForType1Transfer(PROFILE_ID);
            doReturn(true).when(featureServiceClient).isEnabledForProfile(eq(HANDLING_TRANSFER_ESTIMATES_FEATURE), eq(PROFILE_ID))
        when:
            var result = jpnType1ReceivedTransferChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:
            result
    }

    def "validateGetExpectedTimeToRunEstimationValidation"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventForType1Transfer(PROFILE_ID);
            doReturn(List.of()).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
        when:
            var result = jpnType1ReceivedTransferChangeEventProcessor.getExpectedTimeToRunEstimationValidation(event);
        then:
            result != null
            result.getTaskSubType() != null
            //TODO Update these test cases once the logic to identify the exact schedule time is implemented.
            ZonedDateTime.of(2024, 1, 1, 1, 0, 0, 0, UTC).isEqual(result.getEstimatedTime());
    }
}
