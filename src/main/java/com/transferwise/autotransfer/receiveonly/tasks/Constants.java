package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.transfer.api.RequestStateName;
import lombok.experimental.UtilityClass;

import java.util.Set;

@UtilityClass
public class Constants {
	public static final String DEPOSIT_CHANNEL_TRANSFER = "TRANSFER";
	public static final Set<String> TRANSFER_CANCELLED_STATES =
			Set.of(RequestStateName.CANCEL_INITIATED.name(), RequestStateName.CANCELED_WITH_REFUND.name(), RequestStateName.REFUNDED.name());
	public static final String AUTO_TRANSFER_PAYMENT_REF = "auto-transfer";
	public static final String DEPOSIT_EVENT_STEP_ID = "DEPOSIT_EVENT_STEP_ID";
	public static final String DEPOSIT_EVENT_CHANNEL = "DEPOSIT_EVENT_CHANNEL";
	public static final String DEPOSIT_EVENT_CHANNEL_REFERENCE = "DEPOSIT_EVENT_CHANNEL_REFERENCE";
}
