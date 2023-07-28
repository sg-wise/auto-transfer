package com.transferwise.autotransfer.model.notification;

import lombok.Builder;
import lombok.Data;
import lombok.ToString;

@Data
@Builder
@ToString(onlyExplicitlyIncluded = true)
public class InvalidAmountCancellationNotificationPayload {
    private Long transferId;
    private String senderName;
    private String sourceCurrency;
    private AmountInformationPayload limitAmount;
    private AmountInformationPayload moneyAmount;
    private String amountLimit;
}
