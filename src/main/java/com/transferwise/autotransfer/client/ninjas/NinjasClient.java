package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.ninjas.interfaces.Recipient;

public interface NinjasClient {
	Recipient getDefaultRecipientForUser(Long userId, SiteCurrency currency);
}
