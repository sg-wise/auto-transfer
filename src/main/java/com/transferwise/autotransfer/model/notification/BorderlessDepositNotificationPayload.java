package com.transferwise.autotransfer.model.notification;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class BorderlessDepositNotificationPayload {
	private Long transferId;
	private String senderName;
	private String reference;
	private AmountInformationPayload fee;
	private AmountInformationPayload moneyReceived;
	private AmountInformationPayload money;
    private String accountNoMasked;
}
