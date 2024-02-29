package com.transferwise.autotransfer.transferestimates

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils

import static com.transferwise.autotransfer.tasks.KafkaTopics.TRANSFER_STATE_CHANGE
import static com.transferwise.autotransfer.tasks.TaskType.SCHEDULE_ESTIMATES_CALCULATION
import static com.transferwise.autotransfer.transferestimates.processor.transferstatechange.JpnType1ReceivedTransferChangeEventProcessor.HANDLING_TRANSFER_ESTIMATES_FEATURE
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class TransferStateChangeEventConsumerIntTest extends BaseIntegrationSpec {

    final long PROFILE_ID = 100L;

    def "verify that TSCE is consumed and task is created if handler is found."() {
        given:
            doReturn(true).when(featureServiceClient).isEnabledForProfile(eq(HANDLING_TRANSFER_ESTIMATES_FEATURE), eq(PROFILE_ID));

            def event = TransferEstimatesUtils.aTransferStateChangeEventForType1Transfer();
        when:
            testKafkaEventSender.sendEvent(TRANSFER_STATE_CHANGE, event)
        then:
            testTaskHelper.waitForTaskToBeEnqueued(SCHEDULE_ESTIMATES_CALCULATION.name(), null);
            testTaskHelper.waitForTaskToFinish(SCHEDULE_ESTIMATES_CALCULATION.name(), null);

    }
}
