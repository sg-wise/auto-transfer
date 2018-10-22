package com.transferwise.autotransfer.client.transfer;

import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.ninjas.interfaces.Recipient;

public interface TransferClient {
	Long createTransfer(DepositEvent event, Recipient recipient, SiteCurrency targetCurrency, Long userId);
}
