package com.transferwise.autotransfer.transferestimates.transferstatechange.jpn

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils

import static com.transferwise.autotransfer.tasks.KafkaTopics.TRANSFER_STATE_CHANGE
import static com.transferwise.autotransfer.tasks.TaskType.SCHEDULE_ESTIMATE_VALIDATION
import static com.transferwise.autotransfer.transferestimates.transferstatechange.jpn.JpnType1ReceivedTransferStateChangeEventProcessor.HANDLING_TRANSFER_ESTIMATES_FEATURE
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class JpnType1TransferStateChangeEventConsumerIntTest extends BaseIntegrationSpec {

    final long PROFILE_ID = 100L;

    def "verify that TSCE is consumed and task is created if handler is found."() {
        given:
            doReturn(true).when(featureServiceClient).isEnabledForProfile(eq(HANDLING_TRANSFER_ESTIMATES_FEATURE), eq(PROFILE_ID));

            def event = TransferEstimatesUtils.aTransferStateChangeEventForType1Transfer();
        when:
            testKafkaEventSender.sendEvent(TRANSFER_STATE_CHANGE, event)
        then:
            testTaskHelper.waitForTaskToBeEnqueued(SCHEDULE_ESTIMATE_VALIDATION.name(), null);
            testTaskHelper.waitForTaskToFinish(SCHEDULE_ESTIMATE_VALIDATION.name(), null);

    }
}
