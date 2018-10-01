package com.transferwise.autotransfer.client.transfer;

import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.fx.payment.SiteCurrency;

public interface TransferClient {
	Long createTransfer(DepositEvent event, Long recipientId, SiteCurrency targetCurrency, Long userId);
}
