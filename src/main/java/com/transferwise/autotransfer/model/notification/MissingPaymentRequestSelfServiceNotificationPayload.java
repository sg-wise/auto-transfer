package com.transferwise.autotransfer.model.notification;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MissingPaymentRequestSelfServiceNotificationPayload {
	private TransferInformation transfer;
	private SenderInformation sender;

	@Data
	@Builder
	public static class TransferInformation {
		private long id;
		private AmountInformationPayload target;
	}

	@Data
	@Builder
	public static class SenderInformation {
		private String name;
	}
}
