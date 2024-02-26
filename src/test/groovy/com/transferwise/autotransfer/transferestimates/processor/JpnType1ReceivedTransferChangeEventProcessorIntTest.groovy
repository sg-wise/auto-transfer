package com.transferwise.autotransfer.transferestimates.processor

import com.transferwise.autotransfer.client.feature.FeatureServiceClient
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.processor.transferstatechange.JpnType1ReceivedTransferChangeEventProcessor
import com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils
import com.transferwise.transfer.api.TransferStateChangeEvent
import org.springframework.beans.factory.annotation.Autowired

import static com.transferwise.autotransfer.transferestimates.processor.transferstatechange.JpnType1ReceivedTransferChangeEventProcessor.HANDLING_TRANSFER_ESTIMATES_FEATURE
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class JpnType1ReceivedTransferChangeEventProcessorIntTest extends BaseIntegrationSpec {

    @Autowired
    JpnType1ReceivedTransferChangeEventProcessor jpnType1ReceivedTransferChangeEventProcessor;
    @Autowired
    FeatureServiceClient featureServiceClient;

    final long PROFILE_ID = 100

    def "handles Jpn Type 1 transfers with received state"() {
        given:
            TransferStateChangeEvent event = TransferEstimatesUtils.aTransferStateChangeEventForType1Transfer(PROFILE_ID);
            doReturn(true).when(featureServiceClient).isEnabledForProfile(eq(
                HANDLING_TRANSFER_ESTIMATES_FEATURE), eq(PROFILE_ID))
        when:
            var result = jpnType1ReceivedTransferChangeEventProcessor.handles(event);
        then:
            result
    }
}
