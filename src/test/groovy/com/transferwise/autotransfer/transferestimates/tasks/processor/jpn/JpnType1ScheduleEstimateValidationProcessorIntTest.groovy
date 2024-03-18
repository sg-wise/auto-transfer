package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.common.baseutils.clock.ClockUtils
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient
import com.transferwise.transfer.api.TransferStateChangeEvent
import org.springframework.beans.factory.annotation.Autowired

import java.time.ZonedDateTime

import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventForType1Transfer
import static java.time.ZoneOffset.UTC
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.Mockito.doReturn

class JpnType1ScheduleEstimateValidationProcessorIntTest extends BaseIntegrationSpec {
    final long PROFILE_ID = 100

    def setup() {
        ClockUtils.setFrom(ZonedDateTime.of(2024, 1, 1, 1, 0, 0, 0, UTC));
    }

    @Autowired
    JpnType1ScheduleEstimateValidationProcessor jpnType1ScheduleEstimateCalculationProcessor

    @Autowired
    DeliveryEstimatorClient deliveryEstimatorClient

    def "validateGetExpectedTimeToRunEstimationValidation"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventForType1Transfer(PROFILE_ID);
            doReturn(List.of()).when(deliveryEstimatorClient).getHistoricalEstimations(anyLong())
        when:
            var result = jpnType1ScheduleEstimateCalculationProcessor.getTimeToRunEstimateValidation(event);
        then:
            result != null
            result.getTaskSubType() != null
            //TODO Update these test cases once the logic to identify the exact schedule time is implemented.
            ZonedDateTime.of(2024, 1, 1, 1, 0, 0, 0, UTC).isEqual(result.getEstimatedTime());
    }
}
