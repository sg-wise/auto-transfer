package com.transferwise.autotransfer.client.webapp;

import com.transferwise.fx.payment.SiteCurrency;
import org.springframework.stereotype.Service;

import java.util.Currency;

public interface NinjasClient {
	Long getDefaultRecipientForUser(Long profileId, SiteCurrency currency);
}
