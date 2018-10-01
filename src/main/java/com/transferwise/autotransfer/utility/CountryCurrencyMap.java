package com.transferwise.autotransfer.utility;

import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;

public enum CountryCurrencyMap {
	IN(SiteCurrency.INR);

	private SiteCurrency currency;

	CountryCurrencyMap(SiteCurrency currency) {
		this.currency = currency;
	}

	public static SiteCurrency getCurrencyForCountry(Country country) {
		return valueOf(country.countryISO2code()).currency;
	}
}
