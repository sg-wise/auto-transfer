package com.transferwise.autotransfer.tasks.processor

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.TransactionCreatedV2EventHandlingConfiguration
import com.transferwise.autotransfer.tasks.handler.TransactionCreatedV2EventHandler
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.bankstatements.events.TransactionCreatedV2
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

class TransactionCreatedV2EventTaskProcessorTest extends Specification {

	TransactionCreatedV2EventTaskProcessor processor

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

	TransactionCreatedV2EventHandler handler = Mock(TransactionCreatedV2EventHandler)
    TaskConfigurationHelper taskConfigurationHelper = Mock(TaskConfigurationHelper)

	def setup() {
		processor = new TransactionCreatedV2EventTaskProcessor(handler, taskConfigurationHelper)
	}

	def "isTransactional is false"() {
		expect:
			!processor.isTransactional(null)
	}

	def "process results in DONE when event is handled without error"() {
		given:
			def event = aTransferCreatedV2Event()
		when:
			def result = processor.process(aTask(jsonConverter.fromObject(event)))
		then:
			result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
			1 * handler.handle(event)
            1 * taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(_) >> false
	}

	def "process results in COMMIT AND RETRY when event is handled with error"() {
		given:
			def event = aTransferCreatedV2Event()
		when:
			def result = processor.process(aTask(jsonConverter.fromObject(event)))
		then:
			result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
			1 * handler.handle(event) >> { throw new IllegalArgumentException() }
            1 * taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(_) >> false
	}

	static aTransferCreatedV2Event() {
		TransactionCreatedV2.builder()
				.id(123L)
				.currency(SiteCurrency.USD.name())
				.amount(BigDecimal.valueOf(500))
				.source(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_BALANCE_SOURCE)
				.linkingObjectType(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_LINKING_OBJECT_TYPE)
				.linkingObjectId("123456789")
				.externalReference("TRANSFER-123456789")
				.state(TransactionCreatedV2EventHandlingConfiguration.BANK_TRANSACTION_ACTIVE_STATE)
				.build()
	}

	static aTask(String data) {
		new Task(type: TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_LINKING.name(), data: data)
	}
}
