package com.transferwise.autotransfer.utils

import com.transferwise.autotransfer.utility.ReceiveOnlyCountryConfigMap
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification;

class ReceiveOnlyCountryConfigMapTest extends Specification {

	def "get config for IN country"() {
		expect:
			ReceiveOnlyCountryConfigMap.getConfig(Country.IN)?.isPresent()
		and:
			ReceiveOnlyCountryConfigMap.getConfig(Country.IN).get().payoutCurrency == SiteCurrency.INR
		and:
			ReceiveOnlyCountryConfigMap.getConfig(Country.IN).get().additionalTransferAttributes
	}

	def "return empty optional for non configured country"() {
		expect:
			Optional.empty() == ReceiveOnlyCountryConfigMap.getConfig(Country.SG)
	}
}
