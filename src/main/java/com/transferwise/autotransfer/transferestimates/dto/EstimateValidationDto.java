package com.transferwise.autotransfer.transferestimates.dto;

import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EstimateValidationDto {
    private long transferId;
    private long profileId;

    public static EstimateValidationDto fromTransferStateChangeEvent(TransferStateChangeEvent transferStateChangeEvent) {
        return EstimateValidationDto.builder()
            .transferId(transferStateChangeEvent.getTransferId())
            .profileId(transferStateChangeEvent.getTransferSnapshot()
                .getProfileId())
            .build();
    }

}
