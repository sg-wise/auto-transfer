package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn

import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.transferestimates.dto.EstimateValidationDto
import com.transferwise.autotransfer.transferestimates.enums.EstimateValidationTaskSubType
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.japan.type1.interfaces.UpdateType1TransferRequestDto
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus
import com.transferwise.japan.type1.interfaces.shadow.SaveOrUpdateType1ShadowTransfersRequestDto
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.entity.TransferDto
import com.transferwise.transfer.api.entity.TransferStateDto
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import com.transferwise.transfer.client.v3.TransferServiceClientV3
import com.transferwise.transfer.client.v3.dto.DefaultTransferServiceClientResponse
import ee.tw.ss.dto.response.CaseDto
import ee.tw.ss.dto.response.TransferCaseDto
import org.mockito.ArgumentCaptor
import org.springframework.beans.factory.annotation.Autowired
import reactor.core.publisher.Mono
import spock.lang.Unroll

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferStateChangeEvent
import static com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service.SHADOW
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1ShadowTransfersUtils.aJpnType1ShadowTransfersDtoApiResponse
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1Utils.aJpnType1TransferDtoApiResponse
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1Utils.aJpnType1TransferDtoListApiResponse
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.anyString
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class JpnType1EstimateValidationProcessorIntTest extends BaseIntegrationSpec {
    final long PROFILE_ID = 100
    final long TRANSFER_ID = 1

    @Autowired
    TransferServiceClientV3 transferServiceClientV3;

    @Autowired
    JapanVerificationServiceClientV2 japanVerificationServiceClientV2

    def "cancellation initiated when transfer is in received state and estimate validation is live and processing a Type 1 transfer and no ACTIVE self-services are present or current type1 transfer-state is WAITING_FOR_USER_INPUT."() {
        given:
            ArgumentCaptor<UpdateType1TransferRequestDto> type1UpdateRequestCaptor = ArgumentCaptor.forClass(UpdateType1TransferRequestDto.class)
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID, RequestStateName.RECEIVED,
                Set.of(TestFixtures.aTransferAttributeDto(TransferAttributeType.LICENSE_TYPE, TransferAttributeValue.JP_TYPE_1)), PROFILE_ID)

            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())
            doReturn(DefaultTransferServiceClientResponse.successMono(aTransferStateChangeEvent(transferDto))).when(
                stateOperations).markTransferCanceled(anyLong(), anyString());
            doReturn(Mono.just(aJpnType1TransferDtoListApiResponse(existingType1TransferState))).when(
                japanVerificationServiceClientV2).filterType1Transfers(any())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).updateType1Transfer(anyLong(),
                any())
            doReturn(JpnType1Service.LIVE).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));
            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())
            doReturn(Mono.just(selfServices)).when(transferSelfServiceClient).getActiveCases(any());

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

            if (autoRefunded) {
                verify(stateOperations, times(1)).markTransferCanceled(anyLong(), anyString()) || true
            } else {
                verify(stateOperations, never()).markTransferCanceled(anyLong(), anyString()) || true
            }

        and:
            if (updatedJapanType1TransferState != null) {
                verify(japanVerificationServiceClientV2, times(1)).updateType1Transfer(anyLong(), type1UpdateRequestCaptor.capture()) || true
                UpdateType1TransferRequestDto updateRequest = type1UpdateRequestCaptor.getValue()
                assert updateRequest != null
                assert updatedJapanType1TransferState == updateRequest.getType1TransferState()
            } else {
                verify(japanVerificationServiceClientV2, never()).updateType1Transfer(anyLong(), type1UpdateRequestCaptor.capture()) || true
            }

        and:
            ArgumentCaptor<SaveOrUpdateType1ShadowTransfersRequestDto> saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor = ArgumentCaptor.forClass(
                SaveOrUpdateType1ShadowTransfersRequestDto.class);
            verify(japanVerificationServiceClientV2, times(1)).saveOrUpdateJpnType1ShadowTransfer(anyLong(), anyLong(),
                saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.capture())                         || true
            saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.getValue().type1ShadowTransferState == JpnType1TransferStatus.AUTO_REFUNDED

        where:
            selfServices                                          | existingType1TransferState                    || autoRefunded | updatedJapanType1TransferState
            List.of()                                             | JpnType1TransferStatus.TRANSFER_CREATED       || true         | JpnType1TransferStatus.AUTO_REFUNDED
            List.of(aSelfServiceCase("NAME_MISMATCH", "open"))    | JpnType1TransferStatus.WAITING_FOR_USER_INPUT || true         | JpnType1TransferStatus.AUTO_REFUNDED
            List.of(aSelfServiceCase("NAME_MISMATCH", "open"))    | JpnType1TransferStatus.TRANSFER_CREATED       || false        | JpnType1TransferStatus.WAITING_FOR_USER_INPUT
            List.of(aSelfServiceCase("NAME_MISMATCH", "closed"))  | JpnType1TransferStatus.TRANSFER_CREATED       || true         | JpnType1TransferStatus.AUTO_REFUNDED
    }

    @Unroll
    def "cancellation skipped when transfer is in received state and estimate validation is running in SHADOW mode or is a Type 2 transfer."() {
        given:
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID, RequestStateName.RECEIVED,
                Set.of(TestFixtures.aTransferAttributeDto(TransferAttributeType.LICENSE_TYPE, licenseTypeAttributeValue)), PROFILE_ID)

            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())
            doReturn(DefaultTransferServiceClientResponse.successMono(aTransferStateChangeEvent(transferDto))).when(
                stateOperations).markTransferCanceled(anyLong(), anyString());

            doReturn(Mono.just(aJpnType1TransferDtoListApiResponse())).when(japanVerificationServiceClientV2).filterType1Transfers(any())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).updateType1Transfer(anyLong(),
                any())
            doReturn(rolloutState).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));

            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())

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
            verify(japanVerificationServiceClientV2, never()).updateType1Transfer(anyLong(), any()) || true
        and:
            ArgumentCaptor<SaveOrUpdateType1ShadowTransfersRequestDto> saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor = ArgumentCaptor.forClass(
                SaveOrUpdateType1ShadowTransfersRequestDto.class);
            verify(japanVerificationServiceClientV2, times(1)).saveOrUpdateJpnType1ShadowTransfer(anyLong(), anyLong(),
                saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.capture()) || true
            saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.getValue().type1ShadowTransferState == JpnType1TransferStatus.AUTO_REFUNDED

        where:
            licenseTypeAttributeValue        | rolloutState
            TransferAttributeValue.JP_TYPE_1 | SHADOW
            TransferAttributeValue.JP_TYPE_2 | SHADOW
            TransferAttributeValue.JP_TYPE_2 | JpnType1Service.LIVE
    }

    def "no calls to save/update/fetch JapanType1Transfers or cancel transfer when the job is scheduled for Type 2 transfer."() {
        given:
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID, RequestStateName.RECEIVED,
                Set.of(TestFixtures.aTransferAttributeDto(TransferAttributeType.LICENSE_TYPE, TransferAttributeValue.JP_TYPE_2)), PROFILE_ID)

            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())

            doReturn(SHADOW).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));

            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())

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
            verify(japanVerificationServiceClientV2, never()).updateType1Transfer(anyLong(), any()) || true
            verify(japanVerificationServiceClientV2, never()).saveType1Transfer(anyLong(), anyLong(), any()) || true
            verify(japanVerificationServiceClientV2, never()).filterType1Transfers(any()) || true
    }

    def "cancellation not initiated when transfer is in MATCHED state"() {
        given:
            ArgumentCaptor<UpdateType1TransferRequestDto> type1UpdateRequestCaptor = ArgumentCaptor.forClass(UpdateType1TransferRequestDto.class)
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID, RequestStateName.MATCHED,
                Set.of(TestFixtures.aTransferAttributeDto(TransferAttributeType.LICENSE_TYPE, TransferAttributeValue.JP_TYPE_1)), PROFILE_ID)
            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())
            doReturn(Mono.just(aJpnType1TransferDtoListApiResponse())).when(japanVerificationServiceClientV2).filterType1Transfers(any())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).updateType1Transfer(anyLong(),
                any())
            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())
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

    def "cancellation not initiated when transfer has MATCHED historical states"() {
        given:
            ArgumentCaptor<UpdateType1TransferRequestDto> type1UpdateRequestCaptor = ArgumentCaptor.forClass(UpdateType1TransferRequestDto.class)
            TransferDto transferDto = TestFixtures.aTransferDto(TRANSFER_ID, RequestStateName.RECEIVED,
                    Set.of(TestFixtures.aTransferAttributeDto(TransferAttributeType.LICENSE_TYPE, TransferAttributeValue.JP_TYPE_1)), PROFILE_ID)
            transferDto.setStates(List.of(new TransferStateDto(type: RequestStateName.MATCHED)))
            doReturn(DefaultTransferServiceClientResponse.successMono(transferDto)).when(transferOperations).getById(anyLong())
            doReturn(Mono.just(aJpnType1TransferDtoListApiResponse())).when(japanVerificationServiceClientV2).filterType1Transfers(any())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).updateType1Transfer(anyLong(),
                    any())
            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                    anyLong(), anyLong(), any())
            doReturn(JpnType1Service.LIVE).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));
        when:
            testTaskHelper.submitTask(TaskType.ESTIMATE_VALIDATION.name(),
                    EstimateValidationTaskSubType.JAPAN_TYPE_1.name(),
                    EstimateValidationDto.builder()
                            .transferId(TRANSFER_ID)
                            .profileId(PROFILE_ID)
                            .build());
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.ESTIMATE_VALIDATION.name(), EstimateValidationTaskSubType.JAPAN_TYPE_1.name())
            verify(stateOperations, never()).markTransferCanceled(anyLong(), anyString()) || true

        and:
            verify(japanVerificationServiceClientV2, times(1)).updateType1Transfer(anyLong(), type1UpdateRequestCaptor.capture()) || true
            UpdateType1TransferRequestDto updateRequest = type1UpdateRequestCaptor.getValue()
            assert updateRequest != null
            assert updateRequest.getType1TransferState() == JpnType1TransferStatus.PROCESSED

        and:
            ArgumentCaptor<SaveOrUpdateType1ShadowTransfersRequestDto> saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor = ArgumentCaptor.forClass(
                SaveOrUpdateType1ShadowTransfersRequestDto.class);
            verify(japanVerificationServiceClientV2, times(1)).saveOrUpdateJpnType1ShadowTransfer(anyLong(), anyLong(),
                saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.capture()) || true
            saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.getValue().type1ShadowTransferState == JpnType1TransferStatus.PROCESSED
    }

    private TransferCaseDto aSelfServiceCase (String caseType, String state) {
        CaseDto caseDto = new CaseDto(caseType, new Date(), "", new Date(), new Date(), new Date(), new Date(),
            "", "", new Date(), true, state);
        TransferCaseDto transferCaseDto = new TransferCaseDto(caseDto, TRANSFER_ID, true);
        return transferCaseDto;
    }
}
