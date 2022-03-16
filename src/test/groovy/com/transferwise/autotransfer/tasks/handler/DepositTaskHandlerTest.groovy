package com.transferwise.autotransfer.tasks.handler


import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.tasks.domain.IBaseTask
import com.transferwise.tasks.domain.ITaskVersionId
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy
import com.transferwise.tasks.handler.interfaces.ITaskHandler
import org.springframework.context.annotation.Configuration
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

@Configuration
@ContextConfiguration
class DepositTaskHandlerTest extends Specification {

	private ITaskHandler handler

	def setup() {
		handler = new DepositTaskHandler()
	}

	def "should only handle process activity event tasks"() {
		expect:
			handler.handles(getBaseTaskWithType(TaskType.RECEIVE_ONLY_DEPOSIT_TRANSACTION.name()))
			!handler.handles(getBaseTaskWithType("not_deposit_transaction"))
	}

	def "should only process tasks a maximum of 5 times"() {
		expect:
			ExponentialTaskRetryPolicy retryPolicy = (ExponentialTaskRetryPolicy) handler.getRetryPolicy()
			retryPolicy.getMaxCount() == 5
	}

	def getBaseTaskWithType(String type) {
		return new IBaseTask() {
			@Override UUID getId() { return UUID.randomUUID() }
			@Override long getVersion() { return 0 }
			@Override ITaskVersionId getVersionId() { return null }
			@Override String getType() { return type }
			@Override int getPriority() { return 0 }
		}
	}
}
