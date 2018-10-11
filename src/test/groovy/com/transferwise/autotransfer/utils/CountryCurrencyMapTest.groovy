package com.transferwise.autotransfer.utils

import com.transferwise.autotransfer.utility.CountryCurrencyMap
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification;

class CountryCurrencyMapTest extends Specification {

	def "get inr as currency for IN country"() {
		when:
			SiteCurrency siteCurrency = CountryCurrencyMap.getCurrencyForCountry(Country.IN)
		then:
			SiteCurrency.INR == siteCurrency
	}

	def "throw exception for non configured country"() {
		when:
			CountryCurrencyMap.getCurrencyForCountry(Country.SG)
		then:
			thrown(IllegalArgumentException.class)
	}
}
