package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient
import com.transferwise.deliveryestimator.api.response.EstimateDto
import com.transferwise.deliveryestimator.api.response.EstimateWithDelay
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus
import com.transferwise.japan.type1.interfaces.shadow.SaveOrUpdateType1ShadowTransfersRequestDto
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.profile.interfaces.Profile
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.TransferStateChangeEvent
import org.mockito.ArgumentCaptor
import org.springframework.beans.factory.annotation.Autowired
import reactor.core.publisher.Mono

import static com.transferwise.autotransfer.factory.ProfileFactory.aProfileWithProperties
import static com.transferwise.autotransfer.tasks.TaskType.JPN_TYPE_1_NEW_TRANSFER_ESTIMATION
import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1ShadowTransfersUtils.aJpnType1ShadowTransfersDtoApiResponse
import static com.transferwise.fx.payment.SiteCurrency.SGD
import static com.transferwise.fx.payment.SiteCurrency.USD
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class JpnType1NewTransferEstimationProcessorIntTest extends BaseIntegrationSpec {

    final long PROFILE_ID = 100
    final long TRANSFER_ID = 1

    @Autowired
    DeliveryEstimatorClient deliveryEstimatorClient

    @Autowired
    JapanVerificationServiceClientV2 japanVerificationServiceClientV2

    def setup() {
        rateClient.addRate(SiteCurrency.JPY, USD, 0.0066)
        rateClient.addRate(SiteCurrency.JPY, SGD, 1)
    }

    def "should be able to process task successfully and get details from downstream APIs"() {

        given:
            ArgumentCaptor<SaveOrUpdateType1ShadowTransfersRequestDto> saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor = ArgumentCaptor.forClass(
                SaveOrUpdateType1ShadowTransfersRequestDto.class)

            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RequestStateName.NEW)
            event.transferSnapshot.sourceCurrency = SGD.name()
            event.transferSnapshot.targetCurrency = USD.name()

            Profile mockProfile = aProfileWithProperties()

            doReturn(mockProfile).when(profileClient).getProfileById(any())
            doReturn(aDeliveryEstimatorResponse()).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
            doReturn(estimatorWithDelayResponse()).when(deliveryEstimatorClient).calculateEstimatesWithDelay(any())
            doReturn(Mono.just(aJpnType1ShadowTransfersDtoApiResponse())).when(japanVerificationServiceClientV2).saveOrUpdateJpnType1ShadowTransfer(
                anyLong(), anyLong(), any())

        when:
            testTaskHelper.submitTask(JPN_TYPE_1_NEW_TRANSFER_ESTIMATION.name(),
                null,
                event);
        then:
            testTaskHelper.waitForTaskToFinish(JPN_TYPE_1_NEW_TRANSFER_ESTIMATION.name(), null);

            verify(deliveryEstimatorClient, times(1)).getHistoricalEstimations(anyLong()) || true
            verify(deliveryEstimatorClient, times(1)).calculateEstimatesWithDelay(any()) || true
            verify(japanVerificationServiceClientV2, times(1)).saveOrUpdateJpnType1ShadowTransfer(eq(PROFILE_ID), eq(TRANSFER_ID),
                saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.capture())                                    || true

        and:
            assert saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.getValue() != null
            assert saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.getValue().getEstimationComponentAtNewState() != null
            assert saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.getValue().getEstimationComponentAtNewState().getPayinMethodToEstimationsPayload() != null
            assert saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.getValue().getEstimationComponentAtNewState().getPayinMethodToEstimationsPayload().size() == 1
            assert saveOrUpdateType1ShadowTransfersRequestDtoArgumentCaptor.getValue().getType1ShadowTransferState() == JpnType1TransferStatus.TRANSFER_CREATED
    }

    private static List<HistoricalEstimationDto> aDeliveryEstimatorResponse() {
        HistoricalEstimationDto dto = HistoricalEstimationDto.builder()
                .payinChannel("BALANCE")
                .currentState("NEW")
                .build()
        return List.of(dto)
    }

    private static Map<String, EstimateWithDelay> estimatorWithDelayResponse() {
        Map<String, EstimateWithDelay> estimatorResponse = new HashMap<>()
        estimatorResponse.put("BALANCE", EstimateWithDelay.builder().estimates(EstimateDto.builder().build()).build())
        return estimatorResponse
    }
}
