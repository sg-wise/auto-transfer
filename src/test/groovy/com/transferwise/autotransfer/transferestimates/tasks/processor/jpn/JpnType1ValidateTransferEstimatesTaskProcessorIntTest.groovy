package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn

import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.entity.TransferDto
import com.transferwise.transfer.client.v3.TransferServiceClientV3
import com.transferwise.transfer.client.v3.dto.DefaultTransferServiceClientResponse
import org.springframework.beans.factory.annotation.Autowired

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferStateChangeEvent
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.anyString
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class JpnType1ValidateTransferEstimatesTaskProcessorIntTest extends BaseIntegrationSpec {
    final long PROFILE_ID = 100
    final long TRANSFER_ID = 1

    @Autowired
    TransferServiceClientV3 transferServiceClientV3;

    def "cancellation initiated when transfer is in received state"() {
        given:
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID, RequestStateName.RECEIVED)
            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())
            doReturn(DefaultTransferServiceClientResponse.successMono(aTransferStateChangeEvent(transferDto))).when(
                stateOperations).markTransferCanceled(anyLong(), anyString());
        when:
            testTaskHelper.submitTask(TaskType.ESTIMATE_VALIDATION.name(),
                EstimateValidationTaskSubType.JAPAN_TYPE_1.name(),
                EstimateValidationDto.builder()
                    .transferId(TRANSFER_ID)
                    .profileId(PROFILE_ID)
                    .build());
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.ESTIMATE_VALIDATION.name(),
                EstimateValidationTaskSubType.JAPAN_TYPE_1.name())
            verify(stateOperations, times(1)).markTransferCanceled(anyLong(), anyString()) || true
    }

    def "cancellation not initiated when transfer is in NEW state"() {
        given:
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID)
            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())
        when:
            testTaskHelper.submitTask(TaskType.ESTIMATE_VALIDATION.name(),
                EstimateValidationTaskSubType.JAPAN_TYPE_1.name(),
                EstimateValidationDto.builder()
                    .transferId(TRANSFER_ID)
                    .profileId(PROFILE_ID)
                    .build());
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.ESTIMATE_VALIDATION.name(),
                EstimateValidationTaskSubType.JAPAN_TYPE_1.name())
            verify(stateOperations, never()).markTransferCanceled(anyLong(), anyString()) || true
    }
}
