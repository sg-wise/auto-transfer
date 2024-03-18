package com.transferwise.autotransfer.transferestimates.tasks.processor

import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType
import com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils
import com.transferwise.transfer.api.entity.TransferDto
import com.transferwise.transfer.client.v3.dto.DefaultTransferServiceClientResponse

import static com.transferwise.autotransfer.tasks.KafkaTopics.TRANSFER_STATE_CHANGE
import static com.transferwise.autotransfer.tasks.TaskType.ESTIMATE_VALIDATION
import static com.transferwise.autotransfer.tasks.TaskType.SCHEDULE_ESTIMATE_VALIDATION
import static com.transferwise.autotransfer.transferestimates.transferstatechange.jpn.JpnType1ReceivedTransferStateChangeEventProcessor.*
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class ScheduleEstimateValidationTaskProcessorIntTest extends BaseIntegrationSpec {
    final long PROFILE_ID = 100
    final long TRANSFER_ID = 1

    def "should create a task for estimate validation"() {
        given:
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID)
            doReturn(true).when(featureServiceClient).isEnabledForProfile(eq(HANDLING_TRANSFER_ESTIMATES_FEATURE), eq(PROFILE_ID));
            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())
            def event = TransferEstimatesUtils.aTransferStateChangeEventForType1Transfer(PROFILE_ID, TRANSFER_ID);
        when:
            testKafkaEventSender.sendEvent(TRANSFER_STATE_CHANGE, event)
        then:
            testTaskHelper.waitForTaskToBeEnqueued(SCHEDULE_ESTIMATE_VALIDATION.name(), null);
            testTaskHelper.waitForTaskToFinish(SCHEDULE_ESTIMATE_VALIDATION.name(), null);
            testTaskHelper.waitForTaskToBeEnqueued(ESTIMATE_VALIDATION.name(), EstimateValidationTaskSubType.JAPAN_TYPE_1.name());
    }
}
