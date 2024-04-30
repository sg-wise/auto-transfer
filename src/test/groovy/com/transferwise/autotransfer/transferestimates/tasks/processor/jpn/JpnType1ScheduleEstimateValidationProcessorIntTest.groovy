package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.tasks.handler.ScheduleEstimateValidationTaskConfig
import com.transferwise.autotransfer.transferestimates.utils.HistoricalEstimationTestUtils
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.baseutils.clock.ClockUtils
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient
import com.transferwise.deliveryestimator.api.response.EstimateDto
import com.transferwise.deliveryestimator.api.response.EstimateWithDelay
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto
import com.transferwise.japan.type1.interfaces.SaveType1TransferRequestDto
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus
import com.transferwise.japan.type1.interfaces.shadow.EstimationComponentDto
import com.transferwise.japan.type1.interfaces.shadow.JpnType1ShadowTransfersDto
import com.transferwise.japan.type1.interfaces.shadow.SaveOrUpdateType1ShadowTransfersRequestDto
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.transfer.api.TransferStateChangeEvent
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import org.mockito.ArgumentCaptor
import org.springframework.beans.factory.annotation.Autowired
import reactor.core.publisher.Mono

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.EstimationTrigger.API_V3
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.EstimationTrigger.STATE_CHANGE_RECEIVED
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.UNPLANNED_LIQUIDITY_ISSUES_COMPONENT
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.PayinChannel.BALANCE
import static com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service.LIVE
import static com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service.SHADOW
import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1ShadowTransfersUtils.DEFAULT_PAYIN_METHOD
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1ShadowTransfersUtils.aJpnType1ShadowTransfersDto
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1ShadowTransfersUtils.aJpnType1ShadowTransfersDtoApiResponse
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1ShadowTransfersUtils.anEstimationComponentDto
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1ShadowTransfersUtils.now
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1ShadowTransfersUtils.wrapWithApiResponse
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1Utils.aJpnType1TransferDtoApiResponse
import static com.transferwise.transfer.api.RequestStateName.NEW
import static com.transferwise.transfer.api.RequestStateName.RECEIVED
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.JP_TYPE_1
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.JP_TYPE_2
import static java.time.ZoneOffset.UTC
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.anyString
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class JpnType1ScheduleEstimateValidationProcessorIntTest extends BaseIntegrationSpec {
    final long PROFILE_ID = 100
    final long TRANSFER_ID = 1

    @Autowired
    JapanVerificationServiceClientV2 japanVerificationServiceClientV2

    @Autowired
    JpnType1ScheduleEstimateValidationProcessor jpnType1ScheduleEstimateCalculationProcessor

    @Autowired
    DeliveryEstimatorClient deliveryEstimatorClient

    def setup() {
        ClockUtils.setFrom(ZonedDateTime.of(2024, 1, 1, 1, 0, 0, 0, UTC));
    }

    def "validate schedulesEstimateValidation method with different combination for license type attribute and system option"(
        TransferAttributeValue attributeValue, String estimateValidationRolloutState, boolean expectedResult) {
        given:
            def event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RECEIVED, attributeValue)
            doReturn(estimateValidationRolloutState).when(systemOptionServiceSpy).getStringValue(
                eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE), anyString());
            doReturn(Set.of("gmo-bank")).when(systemOptionServiceSpy).getOptionAsSet(eq(SystemOptions.JPN_TYPE1_EXCLUDED_CLIENT_KEYS),
                any());
        when:
            def result = jpnType1ScheduleEstimateCalculationProcessor.schedulesEstimateValidation(event)
        then:
            assert expectedResult == result
        where:
            attributeValue | estimateValidationRolloutState | expectedResult
            JP_TYPE_1      | LIVE                           | true
            JP_TYPE_2      | LIVE                           | true
            null           | LIVE                           | false

            JP_TYPE_1      | SHADOW                         | true
            JP_TYPE_2      | SHADOW                         | true
            null           | SHADOW                         | false

            JP_TYPE_1      | ""                             | false
            JP_TYPE_2      | ""                             | false
            null           | ""                             | false
    }

    def "validateGetExpectedTimeToRunEstimationValidation for Type 2 transfer in Shadow mode when UNPLANNED LIQUIDITY DELAY IS NOT FOUND."() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RECEIVED, JP_TYPE_2);

            List<HistoricalEstimationDto> historicalEstimations = HistoricalEstimationTestUtils.aListOfHistoricalEstimations()

            JpnType1ShadowTransfersDto existingType1Transfer = aJpnType1ShadowTransfersDto();
            existingType1Transfer.estimationComponentAtNewState = anEstimationComponentDto()

            JpnType1ShadowTransfersDto existingType1TransferAfterUpdate = aJpnType1ShadowTransfersDto();
            // Estimates when transfer is setup.
            // estimate for moving from RECEIVED to RFC - 2 hours
            // estimate for moving from RFC to DELIVERED - 4 hours
            EstimationComponentDto estimationComponentDtoAtNewState = anEstimationComponentDto();
            estimationComponentDtoAtNewState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedReceivedTime = now().plusMinutes(120)
            estimationComponentDtoAtNewState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedRfcTime = now().plusMinutes(240)
            estimationComponentDtoAtNewState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedDeliveredTime = now().plusMinutes(480)
            existingType1TransferAfterUpdate.estimationComponentAtNewState = estimationComponentDtoAtNewState

            EstimationComponentDto estimationComponentDtoAtReceivedState = anEstimationComponentDto();
            // After receiving the money,
            // estimate for moving from RECEIVED to RFC - 4 hours
            // estimate for moving from RFC to DELIVERED - 12 hours
            estimationComponentDtoAtReceivedState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedReceivedTime = now().plusMinutes(
                0)
            estimationComponentDtoAtReceivedState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedRfcTime = now().plusMinutes(240)
            estimationComponentDtoAtReceivedState.payinMethodToEstimationsPayload.get(
                DEFAULT_PAYIN_METHOD).estimatedDeliveredTime = now().plusMinutes(960)
            existingType1TransferAfterUpdate.estimationComponentAtReceivedState = estimationComponentDtoAtReceivedState

            existingType1TransferAfterUpdate.deliveryTimeAtNewState = ZonedDateTime.now(ClockHolder.getClock())
            existingType1TransferAfterUpdate.deliveryTimeAtReceivedState = ZonedDateTime.now(ClockHolder.getClock())

            Map<String, EstimateWithDelay> estimationResponse = estimatorWithDelayResponse()
            estimationResponse.get(DEFAULT_PAYIN_METHOD).estimates.estimatedDeliveryDate = Date.from(ClockHolder.getClock().instant().plusSeconds(10))

            doReturn(historicalEstimations).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
            doReturn(estimationResponse).when(deliveryEstimatorClient).calculateEstimatesWithDelay(any())
            doReturn(SHADOW).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE), anyString());

            doReturn(Mono.just(wrapWithApiResponse(List.of(existingType1Transfer))),
                Mono.just(wrapWithApiResponse(List.of(existingType1TransferAfterUpdate))))
                .when(japanVerificationServiceClientV2).filterType1ShadowTransfers(any())

            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())

            ArgumentCaptor<SaveOrUpdateType1ShadowTransfersRequestDto> saveShadowTransferCaptor = ArgumentCaptor.forClass(
                SaveOrUpdateType1ShadowTransfersRequestDto.class)


        when:
            var result = jpnType1ScheduleEstimateCalculationProcessor.getTimeToRunEstimateValidation(event, 1);
        then:
            assert result != null
            // Expected time:
            // adding 2 hours for moving RECEIVED to RFC as per the estimates on NEW state.
            // adding 12 hours for moving from RECEIVED to DELIVERED as per the estimates on RECEIVED state.
            assert now().plusMinutes(120).plusMinutes(720).isEqual(result.getEstimatedTime())

        and:
            assert verify(japanVerificationServiceClientV2, times(2)).filterType1ShadowTransfers(any()) || true
            assert verify(japanVerificationServiceClientV2, times(2)).saveOrUpdateJpnType1ShadowTransfer(eq(PROFILE_ID), eq(TRANSFER_ID),
                saveShadowTransferCaptor.capture())                                                                    || true

        and:
            assert verify(japanVerificationServiceClientV2, never()).saveType1Transfer(anyLong(), anyLong(), any()) || true
            assert verify(japanVerificationServiceClientV2, never()).filterType1Transfers(any()) || true
            assert verify(japanVerificationServiceClientV2, never()).updateType1Transfer(anyLong(), any()) || true

        and:
            assert saveShadowTransferCaptor.getAllValues().size() == 2

        and:
            //Validating the 1st saveShadow transfer request.
            assert saveShadowTransferCaptor.getAllValues().get(0) != null
            assert saveShadowTransferCaptor.getAllValues().get(0).estimationComponentAtReceivedState != null

            assert saveShadowTransferCaptor.getAllValues().get(0).deliveryTimeAtReceivedState != null
            // Using the estimations from estimator (by updating the amount to run it as a Type 1 transfer).
            assert saveShadowTransferCaptor.getAllValues().get(0).deliveryTimeAtReceivedState == ZonedDateTime.ofInstant(
                estimationResponse.get(DEFAULT_PAYIN_METHOD).estimates.estimatedDeliveryDate.toInstant(), ZoneId.systemDefault())

            assert saveShadowTransferCaptor.getAllValues().get(0).deliveryTimeAtNewState != null
            assert saveShadowTransferCaptor.getAllValues().get(0).type1ShadowTransferState == JpnType1TransferStatus.TRANSFER_CREATED
            assert saveShadowTransferCaptor.getAllValues().get(
                0).deliveryTimeAtNewState == existingType1Transfer.estimationComponentAtNewState.payinMethodToEstimationsPayload.get(
                DEFAULT_PAYIN_METHOD).estimatedDeliveredTime

            //Validating the 2nd saveShadow transfer request.
            assert saveShadowTransferCaptor.getAllValues().get(1) != null
            assert saveShadowTransferCaptor.getAllValues().get(1).getPromisedDeliveryTime() != null
            assert saveShadowTransferCaptor.getAllValues().get(1).type1ShadowTransferState == JpnType1TransferStatus.TRANSFER_CREATED
            assert now().plusMinutes(120).plusMinutes(720).isEqual(saveShadowTransferCaptor.getAllValues().get(1).getPromisedDeliveryTime())
    }

    def "validateGetExpectedTimeToRunEstimationValidation for Type 2 transfer in Shadow mode when UNPLANNED LIQUIDITY DELAY IS FOUND."() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RECEIVED, JP_TYPE_2);

            List<HistoricalEstimationDto> historicalEstimations = HistoricalEstimationTestUtils.aListOfHistoricalEstimationsWithUnplannedLiquidityDelay()

            EstimationComponentDto estimationComponentDtoAtNewState = anEstimationComponentDto();
            // Estimates when transfer is setup.
            // estimate for moving from RECEIVED to RFC - 2 hours
            // estimate for moving from RFC to DELIVERED - 4 hours
            estimationComponentDtoAtNewState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedReceivedTime = now().plusMinutes(120)
            estimationComponentDtoAtNewState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedRfcTime = now().plusMinutes(240)
            estimationComponentDtoAtNewState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedDeliveredTime = now().plusMinutes(480)

            JpnType1ShadowTransfersDto existingType1Transfer = aJpnType1ShadowTransfersDto();
            existingType1Transfer.estimationComponentAtNewState = estimationComponentDtoAtNewState

            JpnType1ShadowTransfersDto existingType1TransferAfterUpdate = aJpnType1ShadowTransfersDto();
            existingType1TransferAfterUpdate.estimationComponentAtNewState = estimationComponentDtoAtNewState

            EstimationComponentDto estimationComponentDtoAtReceivedState = anEstimationComponentDto();
            // After receiving the money,
            // estimate for moving from RECEIVED to RFC - 4 hours
            // estimate for moving from RFC to DELIVERED - 12 hours
            estimationComponentDtoAtReceivedState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedReceivedTime = now().plusMinutes(
                0)
            estimationComponentDtoAtReceivedState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedRfcTime = now().plusMinutes(240)
            estimationComponentDtoAtReceivedState.payinMethodToEstimationsPayload.get(
                DEFAULT_PAYIN_METHOD).estimatedDeliveredTime = now().plusMinutes(960)
            existingType1TransferAfterUpdate.estimationComponentAtReceivedState = estimationComponentDtoAtReceivedState

            doReturn(historicalEstimations).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
            doReturn(estimatorWithDelayResponse()).when(deliveryEstimatorClient).calculateEstimatesWithDelay(any())
            doReturn(SHADOW).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE), anyString());

            doReturn(Mono.just(wrapWithApiResponse(List.of(existingType1Transfer))),
                Mono.just(wrapWithApiResponse(List.of(existingType1TransferAfterUpdate))))
                .when(japanVerificationServiceClientV2).filterType1ShadowTransfers(any())

            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())

        when:
            var result = jpnType1ScheduleEstimateCalculationProcessor.getTimeToRunEstimateValidation(event, 1);
        then:
            assert result != null
            assert now().plusMinutes(480).minusMinutes(120).isEqual(result.getEstimatedTime());

        and:
            //Ensuring no interactions with JapanType1Transfers entity.
            assert verify(japanVerificationServiceClientV2, times(2)).filterType1ShadowTransfers(any()) || true
            assert verify(japanVerificationServiceClientV2, never()).saveType1Transfer(anyLong(), anyLong(), any()) || true
            assert verify(japanVerificationServiceClientV2, never()).updateType1Transfer(anyLong(), any()) || true
            //TODO Add more validations.
    }

    def "validateGetExpectedTimeToRunEstimationValidation for Type 1 transfer in Shadow mode when any UNPLANNED LIQUIDITY DELAY IS NOT FOUND."() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID);
            HistoricalEstimationDto historicalEstimationForNewState = HistoricalEstimationTestUtils.aHistoricalEstimationDtoBuilder(NEW)
                .estimatedReceivedTime(Instant.now(ClockHolder.getClock()).plus(120, ChronoUnit.MINUTES))
                .estimatedRfcTime(Instant.now(ClockHolder.getClock()).plus(240, ChronoUnit.MINUTES))
                .estimatedDeliveredTime(Instant.now(ClockHolder.getClock()).plus(480, ChronoUnit.MINUTES))
                .build()
            HistoricalEstimationDto historicalEstimationForReceivedState = HistoricalEstimationTestUtils.aHistoricalEstimationDtoBuilder(RECEIVED,
                STATE_CHANGE_RECEIVED)
                .estimatedReceivedTime(Instant.now(ClockHolder.getClock()).plus(0, ChronoUnit.MINUTES))
                .estimatedRfcTime(Instant.now(ClockHolder.getClock()).plus(240, ChronoUnit.MINUTES))
                .estimatedDeliveredTime(Instant.now(ClockHolder.getClock()).plus(960, ChronoUnit.MINUTES))
                .build()

            List<HistoricalEstimationDto> historicalEstimations = List.of(historicalEstimationForNewState, historicalEstimationForReceivedState)

            doReturn(historicalEstimations).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).saveType1Transfer(anyLong(), anyLong(),
                any())
            doReturn(SHADOW).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE), anyString());

            JpnType1ShadowTransfersDto existingType1Transfer = aJpnType1ShadowTransfersDto();
            existingType1Transfer.estimationComponentAtNewState = anEstimationComponentDto()
            doReturn(Mono.just(wrapWithApiResponse(List.of(existingType1Transfer)))).when(
                japanVerificationServiceClientV2).filterType1ShadowTransfers(any())
            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())

            ArgumentCaptor<SaveType1TransferRequestDto> saveType1TransferCaptor = ArgumentCaptor.forClass(SaveType1TransferRequestDto.class)
            ArgumentCaptor<SaveOrUpdateType1ShadowTransfersRequestDto> saveShadowTransferCaptor = ArgumentCaptor.forClass(
                SaveOrUpdateType1ShadowTransfersRequestDto.class)

        when:
            var result = jpnType1ScheduleEstimateCalculationProcessor.getTimeToRunEstimateValidation(event, 1);
        then:
            assert result != null
            // Expected time:
            // adding 2 hours for moving RECEIVED to RFC as per the estimates on NEW state.
            // adding 12 hours for moving from RECEIVED to DELIVERED as per the estimates on RECEIVED state.
            assert now().plusMinutes(120).plusMinutes(720).isEqual(result.getEstimatedTime());
        and:
            assert verify(japanVerificationServiceClientV2, times(1)).filterType1ShadowTransfers(any()) || true
            assert verify(japanVerificationServiceClientV2, times(1)).saveType1Transfer(eq(PROFILE_ID), eq(TRANSFER_ID),
                saveType1TransferCaptor.capture())                                                    || true
            assert verify(japanVerificationServiceClientV2, times(2)).saveOrUpdateJpnType1ShadowTransfer(eq(PROFILE_ID), eq(TRANSFER_ID),
                saveShadowTransferCaptor.capture())                                                                    || true

        and:
            assert saveType1TransferCaptor.getAllValues().size() == 1
            assert saveShadowTransferCaptor.getAllValues().size() == 2

        and:
            //Validating the 1st saveShadow transfer request.
            assert saveShadowTransferCaptor.getAllValues().get(0) != null
            assert saveShadowTransferCaptor.getAllValues().get(0).estimationComponentAtReceivedState != null
            assert saveShadowTransferCaptor.getAllValues().get(0).type1ShadowTransferState == JpnType1TransferStatus.TRANSFER_CREATED

            assert saveShadowTransferCaptor.getAllValues().get(0).deliveryTimeAtReceivedState != null
            // Using the estimations from estimator (by updating the amount to run it as a Type 1 transfer).
            assert saveShadowTransferCaptor.getAllValues().get(0).deliveryTimeAtReceivedState == ZonedDateTime.ofInstant(
                historicalEstimationForReceivedState.getEstimatedDeliveredTime(), ZoneId.systemDefault())

            assert saveShadowTransferCaptor.getAllValues().get(0).deliveryTimeAtNewState != null
            assert saveShadowTransferCaptor.getAllValues().get(
                0).deliveryTimeAtNewState == existingType1Transfer.estimationComponentAtNewState.payinMethodToEstimationsPayload.get(
                DEFAULT_PAYIN_METHOD).estimatedDeliveredTime

            //Validating the saveType1Transfer transfer request.
            assert saveType1TransferCaptor.getAllValues().get(0) != null
            assert saveType1TransferCaptor.getAllValues().get(0).getJpnType1TransferStatus() == JpnType1TransferStatus.TRANSFER_CREATED
            assert saveType1TransferCaptor.getAllValues().get(0).getPromisedDeliveryTime() != null
            assert now().plusMinutes(120).plusMinutes(720).isEqual(saveType1TransferCaptor.getAllValues().get(0).getPromisedDeliveryTime())

            //Validating the 2nd saveShadow transfer request.
            assert saveShadowTransferCaptor.getAllValues().get(1) != null
            assert saveShadowTransferCaptor.getAllValues().get(1).getPromisedDeliveryTime() != null
            assert saveShadowTransferCaptor.getAllValues().get(1).type1ShadowTransferState == JpnType1TransferStatus.TRANSFER_CREATED
            assert now().plusMinutes(120).plusMinutes(720).isEqual(saveShadowTransferCaptor.getAllValues().get(1).getPromisedDeliveryTime())
    }

    def "validateGetExpectedTimeToRunEstimationValidation for Type 1 transfer in Shadow mode when any UNPLANNED LIQUIDITY DELAY IS FOUND."() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID);
            HistoricalEstimationDto historicalEstimationForNewState = HistoricalEstimationTestUtils.aHistoricalEstimationDtoBuilder(NEW)
                .estimatedReceivedTime(Instant.now(ClockHolder.getClock()).plus(120, ChronoUnit.MINUTES))
                .estimatedRfcTime(Instant.now(ClockHolder.getClock()).plus(240, ChronoUnit.MINUTES))
                .estimatedDeliveredTime(Instant.now(ClockHolder.getClock()).plus(480, ChronoUnit.MINUTES))
                .build()
            HistoricalEstimationDto historicalEstimationForNewStateWithUnplannedLiquidityDelay = HistoricalEstimationTestUtils.aHistoricalEstimationDtoBuilder(
                NEW, API_V3, BALANCE, UNPLANNED_LIQUIDITY_ISSUES_COMPONENT)
                .estimatedReceivedTime(Instant.now(ClockHolder.getClock()).plus(120, ChronoUnit.MINUTES))
                .estimatedRfcTime(Instant.now(ClockHolder.getClock()).plus(240, ChronoUnit.MINUTES))
                .estimatedDeliveredTime(Instant.now(ClockHolder.getClock()).plus(480, ChronoUnit.MINUTES))
                .build()
            HistoricalEstimationDto historicalEstimationForReceivedState = HistoricalEstimationTestUtils.aHistoricalEstimationDtoBuilder(RECEIVED,
                STATE_CHANGE_RECEIVED)
                .estimatedReceivedTime(Instant.now(ClockHolder.getClock()).plus(0, ChronoUnit.MINUTES))
                .estimatedRfcTime(Instant.now(ClockHolder.getClock()).plus(240, ChronoUnit.MINUTES))
                .estimatedDeliveredTime(Instant.now(ClockHolder.getClock()).plus(960, ChronoUnit.MINUTES))
                .build()

            List<HistoricalEstimationDto> historicalEstimations = List.of(historicalEstimationForNewState,
                historicalEstimationForNewStateWithUnplannedLiquidityDelay, historicalEstimationForReceivedState)

            doReturn(historicalEstimations).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).saveType1Transfer(anyLong(), anyLong(),
                any())
            doReturn(SHADOW).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE), anyString());

            JpnType1ShadowTransfersDto existingType1Transfer = aJpnType1ShadowTransfersDto();
            existingType1Transfer.estimationComponentAtNewState = anEstimationComponentDto()
            doReturn(Mono.just(wrapWithApiResponse(List.of(existingType1Transfer)))).when(
                japanVerificationServiceClientV2).filterType1ShadowTransfers(any())
            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())

            ArgumentCaptor<SaveType1TransferRequestDto> saveType1TransferCaptor = ArgumentCaptor.forClass(SaveType1TransferRequestDto.class)
            ArgumentCaptor<SaveOrUpdateType1ShadowTransfersRequestDto> saveShadowTransferCaptor = ArgumentCaptor.forClass(
                SaveOrUpdateType1ShadowTransfersRequestDto.class)

        when:
            var result = jpnType1ScheduleEstimateCalculationProcessor.getTimeToRunEstimateValidation(event, 1);
        then:
            assert result != null
            // Expected time:
            // delivered time at new state is current time + 480 mins.
            // received time at new state is current time + 120 mins.
            // so the expected delivery time would be: transferStateChangeEventTime (i.e., when transfer is received) + 480 mins - 120 mins.
            assert now().plusMinutes(480).minusMinutes(120).isEqual(result.getEstimatedTime())
            //TODO add more cases/validations in follow-up PR.
        and:
            assert verify(japanVerificationServiceClientV2, times(1)).filterType1ShadowTransfers(any()) || true
            assert verify(japanVerificationServiceClientV2, times(1)).saveType1Transfer(eq(PROFILE_ID), eq(TRANSFER_ID),
                saveType1TransferCaptor.capture())                                                    || true
            assert verify(japanVerificationServiceClientV2, times(2)).saveOrUpdateJpnType1ShadowTransfer(eq(PROFILE_ID), eq(TRANSFER_ID),
                saveShadowTransferCaptor.capture())                                                                    || true
    }

    def "when historical estimates are not found in NEW state and shadow transfer is not present for a TYPE 1 transfer."() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID);

            HistoricalEstimationDto historicalEstimationForReceivedState = HistoricalEstimationTestUtils.aHistoricalEstimationDtoBuilder(RECEIVED,
                STATE_CHANGE_RECEIVED)
                .estimatedReceivedTime(Instant.now(ClockHolder.getClock()).plus(0, ChronoUnit.MINUTES))
                .estimatedRfcTime(Instant.now(ClockHolder.getClock()).plus(240, ChronoUnit.MINUTES))
                .estimatedDeliveredTime(Instant.now(ClockHolder.getClock()).plus(960, ChronoUnit.MINUTES))
                .build()

            List<HistoricalEstimationDto> historicalEstimations = List.of(historicalEstimationForReceivedState)

            //Historical estimates in NEW state are not found.
            doReturn(historicalEstimations).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).saveType1Transfer(anyLong(), anyLong(),
                any())

            doReturn(SHADOW).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE), anyString());

            //JVS returns empty response if the transfer is not found.
            doReturn(Mono.empty()).when(japanVerificationServiceClientV2).filterType1ShadowTransfers(any())

            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())

        when:
            var result = jpnType1ScheduleEstimateCalculationProcessor.getTimeToRunEstimateValidation(event,
                ScheduleEstimateValidationTaskConfig.MAX_PROCESSING_TRIES);
        then:
            assert result != null
            assert result.getEstimatedTime() != null
            assert result.getEstimatedTime().isEqual(
                ZonedDateTime.ofInstant(historicalEstimationForReceivedState.getEstimatedDeliveredTime(), ZoneId.systemDefault()))
    }

    def "when historical estimates are not found in NEW state and shadow transfer is not present for a TYPE 2 transfer."() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RECEIVED, JP_TYPE_2);

            HistoricalEstimationDto historicalEstimationForReceivedState = HistoricalEstimationTestUtils.aHistoricalEstimationDtoBuilder(RECEIVED,
                STATE_CHANGE_RECEIVED)
                .estimatedReceivedTime(Instant.now(ClockHolder.getClock()).plus(0, ChronoUnit.MINUTES))
                .estimatedRfcTime(Instant.now(ClockHolder.getClock()).plus(240, ChronoUnit.MINUTES))
                .estimatedDeliveredTime(Instant.now(ClockHolder.getClock()).plus(960, ChronoUnit.MINUTES))
                .build()

            List<HistoricalEstimationDto> historicalEstimations = List.of(historicalEstimationForReceivedState)

            //Historical estimates in NEW state are not found.
            doReturn(historicalEstimations).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).saveType1Transfer(anyLong(), anyLong(),
                any())

            doReturn(SHADOW).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE), anyString());

            Map<String, EstimateWithDelay> estimationResponse = estimatorWithDelayResponse()
            estimationResponse.get(DEFAULT_PAYIN_METHOD).estimates.estimatedDeliveryDate = Date.from(ClockHolder.getClock().instant().plusSeconds(10))

            doReturn(estimationResponse).when(deliveryEstimatorClient).calculateEstimatesWithDelay(any())


            JpnType1ShadowTransfersDto existingType1TransferAfterUpdate = aJpnType1ShadowTransfersDto();
            EstimationComponentDto estimationComponentDtoAtReceivedState = anEstimationComponentDto();
            // After receiving the money,
            // estimate for moving from RECEIVED to RFC - 4 hours
            // estimate for moving from RFC to DELIVERED - 12 hours
            estimationComponentDtoAtReceivedState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedReceivedTime = now().plusMinutes(
                0)
            estimationComponentDtoAtReceivedState.payinMethodToEstimationsPayload.get(DEFAULT_PAYIN_METHOD).estimatedRfcTime = now().plusMinutes(240)
            estimationComponentDtoAtReceivedState.payinMethodToEstimationsPayload.get(
                DEFAULT_PAYIN_METHOD).estimatedDeliveredTime = now().plusMinutes(960)
            existingType1TransferAfterUpdate.estimationComponentAtReceivedState = estimationComponentDtoAtReceivedState

            //JVS returns empty response if the transfer is not found.
            doReturn(Mono.empty(), Mono.just(wrapWithApiResponse(List.of(existingType1TransferAfterUpdate)))).when(japanVerificationServiceClientV2).filterType1ShadowTransfers(any())

            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())

        when:
            var result = jpnType1ScheduleEstimateCalculationProcessor.getTimeToRunEstimateValidation(event,
                ScheduleEstimateValidationTaskConfig.MAX_PROCESSING_TRIES);
        then:
            assert result != null
            assert result.getEstimatedTime() != null
            assert result.getEstimatedTime().isEqual(
                ZonedDateTime.ofInstant(historicalEstimationForReceivedState.getEstimatedDeliveredTime(), ZoneId.systemDefault()))
    }

    private static Map<String, EstimateWithDelay> estimatorWithDelayResponse() {
        Map<String, EstimateWithDelay> estimatorResponse = new HashMap<>()
        estimatorResponse.put(DEFAULT_PAYIN_METHOD, EstimateWithDelay.builder().estimates(EstimateDto.builder().build()).build())
        return estimatorResponse
    }
}
