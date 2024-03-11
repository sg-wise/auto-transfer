package com.transferwise.autotransfer.transferestimates.tasks.processor

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType
import com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils

import static com.transferwise.autotransfer.tasks.KafkaTopics.TRANSFER_STATE_CHANGE
import static com.transferwise.autotransfer.tasks.TaskType.SCHEDULE_ESTIMATE_VALIDATION
import static com.transferwise.autotransfer.tasks.TaskType.ESTIMATE_VALIDATION
import static com.transferwise.autotransfer.transferestimates.processor.transferstatechange.JpnType1ReceivedTransferChangeEventProcessor.HANDLING_TRANSFER_ESTIMATES_FEATURE
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class ScheduleEstimateValidationTaskProcessorIntTest extends BaseIntegrationSpec {
    final long PROFILE_ID = 100

    def "should create a task for estimate validation"() {
        given:
            doReturn(true).when(featureServiceClient).isEnabledForProfile(eq(HANDLING_TRANSFER_ESTIMATES_FEATURE), eq(PROFILE_ID));

            def event = TransferEstimatesUtils.aTransferStateChangeEventForType1Transfer();
        when:
            testKafkaEventSender.sendEvent(TRANSFER_STATE_CHANGE, event)
        then:
            //Validating that event is consumed and task to schedule estimate validation is created & completed.
            testTaskHelper.waitForTaskToBeEnqueued(SCHEDULE_ESTIMATE_VALIDATION.name(), null);
            testTaskHelper.waitForTaskToFinish(SCHEDULE_ESTIMATE_VALIDATION.name(), null);
            //Validating that the task to validate estimates is created with a sub-type.
            testTaskHelper.waitForTaskToBeEnqueued(ESTIMATE_VALIDATION.name(), EstimateValidationTaskSubType.JAPAN_TYPE_1.name());
    }
}
