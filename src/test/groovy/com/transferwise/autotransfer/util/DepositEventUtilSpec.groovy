package com.transferwise.autotransfer.util

import com.transferwise.balance.api.event.v2.DepositEvent
import com.transferwise.balance.api.vo.ChannelValue
import spock.lang.Specification
import spock.lang.Unroll

class DepositEventUtilSpec extends Specification {

	@Unroll
	def "getTransferIdFromDepositEvent works"() {
		given:
			def depositEvent = new DepositEvent([channel: depositChannel])
		expect:
			expectedResult == DepositEventUtil.getTransferIdFromDepositEvent(depositEvent)
		where:
			depositChannel                             || expectedResult
			new ChannelValue("TRANSFER", "1234")       || Optional.of(1234L)
			new ChannelValue("SOMETHING_ELSE", "1234") || Optional.empty()
			new ChannelValue("SOMETHING_ELSE", "")     || Optional.empty()
	}
}
