package com.transferwise.autotransfer.model.notification;

import lombok.Builder;
import lombok.Data;
import lombok.ToString;

@Data
@Builder
public class MissingPaymentRequestSelfServiceNotificationPayload {
	private TransferInformation transfer;
	private SenderInformation sender;
    private Long transferId;
    private String accountNoMasked;

	@Data
	@Builder
	public static class TransferInformation {
		private AmountInformationPayload source;
	}

	@Data
	@Builder
    @ToString(onlyExplicitlyIncluded = true)
	public static class SenderInformation {
		private String name;
	}
}
