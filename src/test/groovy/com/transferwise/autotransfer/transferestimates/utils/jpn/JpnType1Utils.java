package com.transferwise.autotransfer.transferestimates.utils.jpn;

import com.transferwise.japan.apiutils.ApiResponse;
import com.transferwise.japan.type1.interfaces.JpnType1TransferDto;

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
        JpnType1TransferDto jpnType1TransferDto = JpnType1TransferDto.builder().id(1L)
            .build();
        return ApiResponse.<List<JpnType1TransferDto>>builder()
            .data(List.of(jpnType1TransferDto))
            .build();
    }
}
