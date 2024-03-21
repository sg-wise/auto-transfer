package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn

import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType
import com.transferwise.japan.type1.interfaces.UpdateType1TransferRequestDto
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.entity.TransferDto
import com.transferwise.transfer.client.v3.TransferServiceClientV3
import com.transferwise.transfer.client.v3.dto.DefaultTransferServiceClientResponse
import org.mockito.ArgumentCaptor
import org.springframework.beans.factory.annotation.Autowired
import reactor.core.publisher.Mono

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferStateChangeEvent
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1Utils.aJpnType1TransferDtoApiResponse
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1Utils.aJpnType1TransferDtoListApiResponse
import static org.mockito.ArgumentMatchers.any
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

    @Autowired
    JapanVerificationServiceClientV2 japanVerificationServiceClientV2

    def "cancellation initiated when transfer is in received state"() {
        given:
            ArgumentCaptor<UpdateType1TransferRequestDto> type1UpdateRequestCaptor = ArgumentCaptor.forClass(UpdateType1TransferRequestDto.class)
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID, RequestStateName.RECEIVED)
            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())
            doReturn(DefaultTransferServiceClientResponse.successMono(aTransferStateChangeEvent(transferDto))).when(
                stateOperations).markTransferCanceled(anyLong(), anyString());
            doReturn(Mono.just(aJpnType1TransferDtoListApiResponse())).when(japanVerificationServiceClientV2).filterType1Transfers(any())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).updateType1Transfer(anyLong(),
                any())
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
        and:
            verify(japanVerificationServiceClientV2, times(1)).updateType1Transfer(anyLong(), type1UpdateRequestCaptor.capture()) || true
            UpdateType1TransferRequestDto updateRequest = type1UpdateRequestCaptor.getValue()
            assert updateRequest != null
            assert updateRequest.getType1TransferState() == JpnType1TransferStatus.AUTO_REFUNDED
    }

    def "cancellation not initiated when transfer is in MATCHED state"() {
        given:
            ArgumentCaptor<UpdateType1TransferRequestDto> type1UpdateRequestCaptor = ArgumentCaptor.forClass(UpdateType1TransferRequestDto.class)
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID, RequestStateName.MATCHED)
            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())
            doReturn(Mono.just(aJpnType1TransferDtoListApiResponse())).when(japanVerificationServiceClientV2).filterType1Transfers(any())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).updateType1Transfer(anyLong(),
                any())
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

        and:
            verify(japanVerificationServiceClientV2, times(1)).updateType1Transfer(anyLong(), type1UpdateRequestCaptor.capture()) || true
            UpdateType1TransferRequestDto updateRequest = type1UpdateRequestCaptor.getValue()
            assert updateRequest != null
            assert updateRequest.getType1TransferState() == JpnType1TransferStatus.PROCESSED
    }
}
