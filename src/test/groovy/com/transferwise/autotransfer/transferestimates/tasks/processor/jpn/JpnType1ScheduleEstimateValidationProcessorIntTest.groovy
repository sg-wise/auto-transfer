package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.utils.HistoricalEstimationTestUtils
import com.transferwise.common.baseutils.clock.ClockUtils
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.transfer.api.TransferStateChangeEvent
import org.springframework.beans.factory.annotation.Autowired
import reactor.core.publisher.Mono

import java.time.ZonedDateTime

import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute
import static com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1Utils.aJpnType1TransferDtoApiResponse
import static java.time.ZoneOffset.UTC
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.Mockito.doReturn

class JpnType1ScheduleEstimateValidationProcessorIntTest extends BaseIntegrationSpec {
    final long PROFILE_ID = 100

    @Autowired
    JapanVerificationServiceClientV2 japanVerificationServiceClientV2

    @Autowired
    JpnType1ScheduleEstimateValidationProcessor jpnType1ScheduleEstimateCalculationProcessor

    @Autowired
    DeliveryEstimatorClient deliveryEstimatorClient

    def setup() {
        ClockUtils.setFrom(ZonedDateTime.of(2024, 1, 1, 1, 0, 0, 0, UTC));
    }

    def "validateGetExpectedTimeToRunEstimationValidation"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID);
            List<HistoricalEstimationDto> historicalEstimations = HistoricalEstimationTestUtils.aListOfHistoricalEstimations()
            doReturn(historicalEstimations).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
            doReturn(Mono.just(aJpnType1TransferDtoApiResponse())).when(japanVerificationServiceClientV2).saveType1Transfer(anyLong(), anyLong(),
                any())
        when:
            var result = jpnType1ScheduleEstimateCalculationProcessor.getTimeToRunEstimateValidation(event);
        then:
            result != null
            result.getTaskSubType() != null
            //TODO Update these test cases once the logic to identify the exact schedule time is implemented.
            ZonedDateTime.of(2024, 1, 1, 1, 0, 0, 0, UTC).isEqual(result.getEstimatedTime());
    }
}
