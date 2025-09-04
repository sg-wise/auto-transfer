package com.transferwise.autotransfer.transferestimates.utils

import com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.deliveryestimator.historicalestimation.api.response.HistoricalEstimationDto
import com.transferwise.transfer.api.RequestStateName

import java.time.Instant

import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.EstimationTrigger.API_V3
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.EstimationTrigger.STATE_CHANGE_RECEIVED
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.CONSTANT_DELIVERY_SCHEDULE
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.MatchedComponentType.UNPLANNED_LIQUIDITY_ISSUES_COMPONENT
import static com.transferwise.autotransfer.transferestimates.HistoricalEstimationUtils.PayinChannel.BALANCE

class HistoricalEstimationTestUtils {
    static List<HistoricalEstimationDto> aListOfHistoricalEstimations() {
        return List.of(aHistoricalEstimationDtoBuilder(RequestStateName.RECEIVED, STATE_CHANGE_RECEIVED).build(),
            aHistoricalEstimationDtoBuilder(RequestStateName.NEW, API_V3).build())
    }

    static List<HistoricalEstimationDto> aListOfHistoricalEstimationsWithUnplannedLiquidityDelay() {
        return List.of(aHistoricalEstimationDtoBuilder(RequestStateName.RECEIVED, STATE_CHANGE_RECEIVED).build(),
            aHistoricalEstimationDtoBuilder(RequestStateName.NEW, API_V3, BALANCE, UNPLANNED_LIQUIDITY_ISSUES_COMPONENT).build(),
            aHistoricalEstimationDtoBuilder(RequestStateName.NEW, API_V3).build())
    }

    static HistoricalEstimationDto.HistoricalEstimationDtoBuilder aHistoricalEstimationDtoBuilder(
        RequestStateName transferState = RequestStateName.NEW,
        HistoricalEstimationUtils.EstimationTrigger estimationTrigger = API_V3,
        HistoricalEstimationUtils.PayinChannel payinChannel = BALANCE,
        HistoricalEstimationUtils.MatchedComponentType matchedComponentType = CONSTANT_DELIVERY_SCHEDULE) {

        def currentTime = Instant.now(ClockHolder.getClock())

        def dtoBuilder = HistoricalEstimationDto.builder()
            .currentState(transferState.name())
            .trigger(estimationTrigger.name())
            .payinChannel(payinChannel.name())
            .matchedComponentType(matchedComponentType?.name())
            .estimatedDeliveredTime(currentTime)
            .calculationTime(currentTime)
            .estimatedReceivedTime(currentTime)
            .estimatedRfcTime(currentTime)
            .estimatedMatchedTime(currentTime)
            .estimatedDeliveredTime(currentTime)

        return dtoBuilder
    }
}
