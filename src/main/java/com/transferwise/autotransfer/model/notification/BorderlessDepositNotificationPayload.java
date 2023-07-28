package com.transferwise.autotransfer.model.notification;

import lombok.Builder;
import lombok.Data;
import lombok.ToString;

@Data
@Builder
@ToString(onlyExplicitlyIncluded = true)
public class BorderlessDepositNotificationPayload {
	private Long transferId;
	private String senderName;
	private String reference;
	private AmountInformationPayload fee;
	private AmountInformationPayload moneyReceived;
	private AmountInformationPayload money;
    private String accountNoMasked;
}
