package com.transferwise.autotransfer.client.ninjas;

import com.transferwise.fx.payment.SiteCurrency;

public interface NinjasClient {
	Long getDefaultRecipientForUser(Long profileId, SiteCurrency currency);
}
