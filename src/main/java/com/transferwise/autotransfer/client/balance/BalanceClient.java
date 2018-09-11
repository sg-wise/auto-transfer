package com.transferwise.autotransfer.client.balance;

import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;

import java.util.List;

public interface BalanceClient {
	public List<Country> getAutoTransferEnabledCountries();
	public List<SiteCurrency> getBankDetailsEnabledCurrencies();
}
