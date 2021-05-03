package com.transferwise.autotransfer.factory

import com.transferwise.common.domain.Country
import com.transferwise.profile.interfaces.Address


class AddressFactory {
	static Address anAddress(Country country, String state = null) {
		Address.builder()
		.countryIso2Code(country.countryISO2code())
		.countryIso3Code(country.countryISO3code())
		.stateCode(state)
		.build()
	}

	static Address anInAddress() {
		anAddress(Country.IN)
	}

	static Address aSingaporeanAddress() {
		anAddress(Country.SG)
	}

	static Address aMalaysianAddress() {
		anAddress(Country.MY)
	}

	static Address aJapaneseAddress() {
		anAddress(Country.JP)
	}
}
