package com.transferwise.autotransfer.transferestimates.utils.jpn;

import com.transferwise.japan.apiutils.ApiResponse;
import com.transferwise.japan.type1.interfaces.JpnType1TransferDto;
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus;

import java.util.List;

public class JpnType1Utils {
    public static ApiResponse<JpnType1TransferDto> aJpnType1TransferDtoApiResponse() {
        JpnType1TransferDto jpnType1TransferDto = JpnType1TransferDto.builder().id(1L)
            .build();
        return ApiResponse.<JpnType1TransferDto>builder()
            .data(jpnType1TransferDto)
            .build();
    }

    public static ApiResponse<List<JpnType1TransferDto>> aJpnType1TransferDtoListApiResponse() {
        return aJpnType1TransferDtoListApiResponse(null);
    }

    public static ApiResponse<List<JpnType1TransferDto>> aJpnType1TransferDtoListApiResponse(JpnType1TransferStatus jpnType1TransferStatus) {
        JpnType1TransferDto jpnType1TransferDto = JpnType1TransferDto.builder().id(1L).type1TransferState(jpnType1TransferStatus)
            .build();
        return ApiResponse.<List<JpnType1TransferDto>>builder()
            .data(List.of(jpnType1TransferDto))
            .build();
    }
}
