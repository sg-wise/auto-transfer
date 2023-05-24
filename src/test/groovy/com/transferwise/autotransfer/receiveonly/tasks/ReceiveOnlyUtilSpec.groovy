package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.vo.ChannelValue
import com.wise.balance.interfaces.vo.ExternalLedgerEntryValue
import com.wise.balance.interfaces.vo.FeeInformationValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.RateValue
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Instant

class ReceiveOnlyUtilSpec extends Specification {

	@Unroll
	def "getTransferIdFromDepositEvent works"() {
		expect:
			def depositTransferId = ReceiveOnlyUtil.getTransferIdFromDepositEvent(aDepositEvent(depositChannel, depositChannelRef))
			expectedId.isEmpty() ? depositTransferId.isEmpty() : expectedId.get() == depositTransferId.get()
		where:
			depositChannel | depositChannelRef || expectedId
			"TRANSFER"     | "123"             || Optional.of(123L)
			"RANDOM"       | "123"             || Optional.empty()
			"TRANSFER"     | "abcd"            || Optional.empty()
	}

	def aDepositEvent(String depositChannel, String depositChannelRef) {
		def depositEvent = EventFactory.aDepositEvent()
		depositEvent.setChannel(new ChannelValue(depositChannel, depositChannelRef))
		return depositEvent
	}
}
