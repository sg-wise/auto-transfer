package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MissingExcessMoneyRecipientNotificationEvent {
    private Long eventProfileId;
    private Long excessMoneyProfileId;
    private SiteCurrency eventCurrency;
    private boolean shouldDeactivateImmediately;

}
