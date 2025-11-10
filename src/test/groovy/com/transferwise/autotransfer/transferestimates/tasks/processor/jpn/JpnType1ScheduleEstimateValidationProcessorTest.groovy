package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn

import com.transferwise.autotransfer.transferestimates.service.EstimatorService
import com.transferwise.autotransfer.transferestimates.service.TransferService
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1ShadowService
import com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.baseutils.clock.ClockUtils
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto
import com.transferwise.transfer.api.TransferStateChangeEvent
import io.micrometer.core.instrument.MeterRegistry
import spock.lang.Specification

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.EstimationTrigger.API_V3
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.EstimationTrigger.STATE_CHANGE_RECEIVED
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.CONSTANT_DELIVERY_SCHEDULE
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.UNPLANNED_LIQUIDITY_ISSUES_COMPONENT
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.PayinChannel.BALANCE
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.PayinChannel.BANK_TRANSFER
import static com.transferwise.autotransfer.transferestimates.utils.HistoricalEstimationTestUtils.aHistoricalEstimationDtoBuilder
import static com.transferwise.transfer.api.RequestStateName.NEW
import static com.transferwise.transfer.api.RequestStateName.RECEIVED
import static java.time.temporal.ChronoUnit.MINUTES

class JpnType1ScheduleEstimateValidationProcessorTest extends Specification {

    JpnType1ScheduleEstimateValidationProcessor jpnType1ScheduleEstimateValidationProcessor
    JpnType1Service jpnType1Service = Mock(JpnType1Service)
    TransferService transferService = Mock(TransferService)
    EstimatorService estimatorService = Mock(EstimatorService)
    JpnType1ShadowService jpnType1ShadowService = Mock(JpnType1ShadowService)
    MeterRegistry meterRegistry = Mock(MeterRegistry)

    def setup() {
        ClockUtils.setFrom(ZonedDateTime.of(2024, 1, 1, 1, 0, 0, 0, ZoneId.of("Asia/Tokyo")))
        jpnType1ScheduleEstimateValidationProcessor = new JpnType1ScheduleEstimateValidationProcessor(jpnType1Service, transferService,
            jpnType1ShadowService, estimatorService, meterRegistry)
    }

    def "uses estimated time at NEW state if problematic delays are present"() {
        given:
            estimatorService.fetchHistoricalEstimates(_ as TransferStateChangeEvent) >> getHistoricalEstimatesWithProblematicDelays()
            def event = TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute()
            event.eventTime = Date.from(Instant.now(ClockHolder.getClock()))
        when:
            def scheduleEstimationValidationDto = jpnType1ScheduleEstimateValidationProcessor.getTimeToRunEstimateValidation(event, 1)
        then:
            assert scheduleEstimationValidationDto != null
            //Estimated time would be the eventTime + estimatedDeliveryTimeAtNewState (120M) minus estimatedReceivedTimeAtReceivedState (10M)
            assert Instant.now(ClockHolder.getClock()).plus(120, MINUTES).minus(10,
                MINUTES) == scheduleEstimationValidationDto.getEstimatedTime().toInstant()
    }

    def "uses estimated time at RECEIVED state if problematic delays are not present"() {
        given:
            Instant currentTime = Instant.now(ClockHolder.getClock())
            estimatorService.fetchHistoricalEstimates(_ as TransferStateChangeEvent) >> getHistoricalEstimatesWithoutProblematicDelays()
            def event = TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute()
            event.setEventTime(Date.from(currentTime.plus(receiveEventTimeFromCurrent, MINUTES)))
        when:
            def scheduleEstimationValidationDto = jpnType1ScheduleEstimateValidationProcessor.getTimeToRunEstimateValidation(event, 1)
        then:
            assert scheduleEstimationValidationDto != null
            /*
            Received estimations are used if there are no problematic delays.
            The promisedDeliveryTime/estimatedTime for scheduling the job to validate estimations
            is calculated based on different components.
            -> 10 MINUTES (time taken to move from RECEIVED to RFC as per estimations in NEW state.
            -> 40 MINUTES (time taken to move from RFC to DELIVERED as per estimations in RECEIVED state.
             */
            assert currentTime.plus(expectedEstimatedTimeFromCurreny, MINUTES) == scheduleEstimationValidationDto.getEstimatedTime().toInstant()
        where:
            receiveEventTimeFromCurrent | expectedEstimatedTimeFromCurreny
            0                           | 120 // max(0 + 50, 120) = 120
            60                          | 120 // max(60 + 50, 120) = 120
            69                          | 120 // max(69 + 50, 120) = 120
            71                          | 121 // max(71 + 50, 120) = 121
            80                          | 130 // max(80 + 50, 120) = 130
    }

    private static List<HistoricalEstimationDto> getHistoricalEstimatesWithoutProblematicDelays() {
        Instant currentTime = Instant.now(ClockHolder.getClock())
        return List.of(aHistoricalEstimationDtoBuilder(RECEIVED, STATE_CHANGE_RECEIVED, BALANCE, CONSTANT_DELIVERY_SCHEDULE)
            .calculationTime(currentTime.minus(10, MINUTES))
            .estimatedRfcTime(currentTime.plus(30, MINUTES))
            .estimatedDeliveredTime(currentTime.plus(70, MINUTES))
            .build(),
            aHistoricalEstimationDtoBuilder(NEW, API_V3, BALANCE, null)
                .estimatedDeliveredTime(currentTime.plus(120, MINUTES))
                .calculationTime(currentTime.minus(60, MINUTES))
                .estimatedReceivedTime(currentTime.plus(10, MINUTES))
                .estimatedRfcTime(currentTime.plus(20, MINUTES))
                .build(),
            aHistoricalEstimationDtoBuilder(NEW, API_V3, BANK_TRANSFER, CONSTANT_DELIVERY_SCHEDULE)
                .estimatedDeliveredTime(currentTime.plus(120, MINUTES).minus(1, ChronoUnit.HOURS))
                .calculationTime(currentTime.minus(60, MINUTES))
                .build())
    }

    private static List<HistoricalEstimationDto> getHistoricalEstimatesWithProblematicDelays() {
        Instant currentTime = Instant.now(ClockHolder.getClock())

        List<HistoricalEstimationDto> historicalEstimatesList = new ArrayList<>(getHistoricalEstimatesWithoutProblematicDelays())
        historicalEstimatesList.add(aHistoricalEstimationDtoBuilder(NEW, API_V3, BALANCE, UNPLANNED_LIQUIDITY_ISSUES_COMPONENT)
            .estimatedDeliveredTime(currentTime.plus(120, MINUTES).plus(10, MINUTES))
            .calculationTime(currentTime.minus(20, MINUTES))
            .build())

        return historicalEstimatesList
    }

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }
}
