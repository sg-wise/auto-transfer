package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.autotransfer.client.paymentrequest.PaymentRequestClient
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
			null                || AUTO_TRANSFER_PAYMENT_REF
			"Test Name"         || "Test Name"
			"Really long names" || "Really long nam"
	}

	def aPayer(payerName) {
		new PaymentRequestClient.PayerValue(payerName)
	}
}
