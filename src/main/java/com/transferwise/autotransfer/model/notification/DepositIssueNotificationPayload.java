package com.transferwise.autotransfer.model.notification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DepositIssueNotificationPayload {

	private TransferInformation transfer;

	@Builder
	@Data
	public static class TransferInformation {
		private AmountInformationPayload source;
		private AmountInformationPayload target;
	}
}
