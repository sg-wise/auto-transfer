package com.transferwise.autotransfer.tasks.handler

import com.transferwise.autotransfer.tasks.DepositTaskProcessor
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.TestTaskConfiguration
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import com.transferwise.tasks.handler.interfaces.ITaskHandler
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

@Configuration
@ContextConfiguration
@Import(TestTaskConfiguration)
class DepositTaskHandlerTest extends Specification {

	private ITaskHandler handler

	def setup() {
		handler = new DepositTaskHandler()
	}

	def "should only handle process activity event tasks"() {
		expect:
			handler.handles(TaskType.DEPOSIT_TRANSACTION.name())
			!handler.handles("not_deposit_transaction")
	}

	def "should only process tasks a maximum of ten time"() {
		expect:
			ExponentialTaskRetryPolicy retryPolicy = (ExponentialTaskRetryPolicy) handler.getRetryPolicy()
			retryPolicy.getMaxCount() == 5
	}

	def "should process with depositTask processor"() {
		expect:
			ISyncTaskProcessor processor = handler.processor
			processor instanceof DepositTaskProcessor
	}
}
