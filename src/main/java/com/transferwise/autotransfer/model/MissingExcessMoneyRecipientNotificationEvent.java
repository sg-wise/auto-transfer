package com.transferwise.autotransfer.model;

import com.transferwise.fx.payment.SiteCurrency;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MissingExcessMoneyRecipientNotificationEvent {
    private Long depositProfileId;
    private Long excessMoneyProfileId;
    private SiteCurrency depositCurrency;
}
