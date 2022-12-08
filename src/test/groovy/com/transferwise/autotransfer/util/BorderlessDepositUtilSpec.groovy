package com.transferwise.autotransfer.util


import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.vo.ChannelValue
import spock.lang.Specification
import spock.lang.Unroll

class BorderlessDepositUtilSpec extends Specification {

	@Unroll
	def "getTransferIdFromDepositEvent works"() {
		given:
			def depositEvent = new DepositEvent([channel: depositChannel])
		expect:
			expectedResult == BorderlessDepositUtil.getTransferIdFromDepositEvent(depositEvent)
		where:
			depositChannel                             || expectedResult
			new ChannelValue("TRANSFER", "1234") || Optional.of(1234L)
			new ChannelValue("SOMETHING_ELSE", "1234") || Optional.empty()
			new ChannelValue("SOMETHING_ELSE", "")     || Optional.empty()
	}
}
