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
public class ValidateTransferEstimatesTaskPayload {
    private long transferId;
    private long profileId;

    public static ValidateTransferEstimatesTaskPayload fromTransferStateChangeEvent(TransferStateChangeEvent transferStateChangeEvent) {
        return ValidateTransferEstimatesTaskPayload.builder()
            .transferId(transferStateChangeEvent.getTransferId())
            .profileId(transferStateChangeEvent.getTransferSnapshot()
                .getProfileId())
            .build();
    }

}
