package com.transferwise.autotransfer.util;

import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.balance.api.vo.ChannelValue;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;

import java.util.Optional;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_CHANNEL_TRANSFER;

@UtilityClass
public class DepositEventUtil {

	public static Optional<Long> getTransferIdFromDepositEvent(DepositEvent depositEvent) {
		return Optional.ofNullable(depositEvent.getChannel())
				.filter(ch -> DEPOSIT_CHANNEL_TRANSFER.equals(ch.getName()))
				.map(ChannelValue::getReferenceId)
				.map(StringUtils::trimToNull)
				.map(Long::parseLong);
	}
}
