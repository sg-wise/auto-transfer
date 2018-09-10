package com.transferwise.autotransfer.client.balance;

import com.transferwise.common.domain.Country;

import java.util.List;

public interface BalanceClient {
	public List<Country> getAutoTransferEnabledCountries();
}
