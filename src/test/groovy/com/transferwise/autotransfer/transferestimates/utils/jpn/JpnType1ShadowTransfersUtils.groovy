package com.transferwise.autotransfer.transferestimates.utils.jpn

import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.japan.apiutils.ApiResponse
import com.transferwise.japan.type1.interfaces.shadow.EstimationComponentDto
import com.transferwise.japan.type1.interfaces.shadow.EstimationsDto
import com.transferwise.japan.type1.interfaces.shadow.JpnType1ShadowTransfersDto

import java.time.ZonedDateTime

class JpnType1ShadowTransfersUtils {
    static final String DEFAULT_PAYIN_METHOD = "BALANCE"

    static JpnType1ShadowTransfersDto aJpnType1ShadowTransfersDto() {
        return JpnType1ShadowTransfersDto.builder().id(1L)
            .build();
    }

    static ApiResponse<JpnType1ShadowTransfersDto> aJpnType1ShadowTransfersDtoApiResponse() {
        JpnType1ShadowTransfersDto jpnType1ShadowTransfersDto = aJpnType1ShadowTransfersDto()
        return ApiResponse.<JpnType1ShadowTransfersDto> builder()
            .data(jpnType1ShadowTransfersDto)
            .build();
    }

    static ApiResponse<List<JpnType1ShadowTransfersDto>> aJpnType1ShadowTransfersListDtoApiResponse() {
        JpnType1ShadowTransfersDto jpnType1ShadowTransfersDto = aJpnType1ShadowTransfersDto()
        return ApiResponse.<List<JpnType1ShadowTransfersDto>> builder()
            .data(List.of(jpnType1ShadowTransfersDto))
            .build();
    }

    static EstimationComponentDto anEstimationComponentDto() {
        return EstimationComponentDto.builder().payinMethodToEstimationsPayload(aMapOfPayinMethodToEstimationDto()).build()
    }

    static Map<String, EstimationsDto> aMapOfPayinMethodToEstimationDto() {
        return Map.of(DEFAULT_PAYIN_METHOD, anEstimationDto())
    }

    static EstimationsDto anEstimationDto() {
        return EstimationsDto.builder()
            .estimatedReceivedTime(ZonedDateTime.now(ClockHolder.getClock()))
            .estimatedRfcTime(ZonedDateTime.now(ClockHolder.getClock()))
            .estimatedDeliveredTime(ZonedDateTime.now(ClockHolder.getClock()))
            .build()
    }

    static ApiResponse wrapWithApiResponse(def responseData) {
        return ApiResponse.builder().data(responseData).build()
    }

    static ZonedDateTime now() {
        return ZonedDateTime.now(ClockHolder.getClock())
    }
}
