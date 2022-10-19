package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.payer.interfaces.PayerValue
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.AUTO_TRANSFER_PAYMENT_REF

class IndiaReceiveOnlyProfileHandlerSpec extends Specification {

	@Unroll
	def "getPaymentReference works"() {
		expect:
			expectedRef == IndiaReceiveOnlyProfileHandler.getPaymentReference(aPayer(payer))
		where:
			payer               || expectedRef
			""                  || AUTO_TRANSFER_PAYMENT_REF
			"Test Name"         || "Test Name"
			"Really long names" || "Really long names"
	}

	def aPayer(payerName) {
		new PayerValue(UUID.fromString("a915881f-7efc-43d4-b09b-d5031773b768"), payerName, null)
	}
}
