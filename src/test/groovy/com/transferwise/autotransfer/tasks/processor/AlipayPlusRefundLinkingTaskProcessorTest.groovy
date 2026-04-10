package com.transferwise.autotransfer.tasks.processor

import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.handler.AlipayPlusRefundLinkingEventHandler
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.bankstatements.events.TransactionCreatedV2
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

class AlipayPlusRefundLinkingTaskProcessorTest extends Specification {

	AlipayPlusRefundLinkingTaskProcessor processor

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

	AlipayPlusRefundLinkingEventHandler handler = Mock(AlipayPlusRefundLinkingEventHandler)

	def setup() {
		processor = new AlipayPlusRefundLinkingTaskProcessor(handler)
	}

	def "isTransactional is false"() {
		expect:
			!processor.isTransactional(null)
	}

	def "process results in DONE when event is handled without error"() {
		given:
			def event = anAlipayPlusRefundEvent()
		when:
			def result = processor.process(aTask(jsonConverter.fromObject(event)))
		then:
			result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
			1 * handler.handle(event)
	}

	def "process results in COMMIT AND RETRY when event is handled with error"() {
		given:
			def event = anAlipayPlusRefundEvent()
		when:
			def result = processor.process(aTask(jsonConverter.fromObject(event)))
		then:
			result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
			1 * handler.handle(event) >> { throw new IllegalArgumentException() }
	}

	static anAlipayPlusRefundEvent() {
		TransactionCreatedV2.builder()
				.id(123L)
				.eventUuid(UUID.randomUUID())
				.currency(SiteCurrency.USD.name())
				.amount(BigDecimal.valueOf(500))
				.source("ALIPAY_PLUS_JSON")
				.externalReference("REF123_PARTIAL_REFUND")
				.state("ACTIVE")
				.build()
	}

	static aTask(String data) {
		new Task(type: TaskType.ALIPAY_PLUS_REFUND_LINKING.name(), data: data)
	}
}
