package com.transferwise.autotransfer.tasks

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.balance.api.event.v2.DepositEvent
import org.apache.kafka.clients.consumer.ConsumerRecord
import spock.lang.Specification

import static com.transferwise.tasks.ITasksService.AddTaskRequest

class DepositEventConsumerTest extends Specification {
	DepositEventConsumer depositEventConsumer
	DepositEventTaskIdentifier depositEventPrecondition

	def setup() {
		depositEventPrecondition = Mock(DepositEventTaskIdentifier.class)
		depositEventConsumer = new DepositEventConsumer(depositEventPrecondition)
	}

	def "should listen to the correct channel and message type"() {
		given:
			DepositEventConsumer depositEventConsumer = new DepositEventConsumer(depositEventPrecondition)
		expect:
			depositEventConsumer.getTopicName() == KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC
			depositEventConsumer instanceof KafkaToTaskConsumer
		and:
			depositEventConsumer.getMessageType() == DepositEvent
	}

	def "should add task of type RECEIVE_ONLY_DEPOSIT_TRANSACTION"() {
		given:
			AddTaskRequest addTaskRequest = new AddTaskRequest()
			DepositEvent depositEvent = EventFactory.aDepositEvent()
			String depositEventPayload = TestObjectMapper.instance.writeValueAsString(depositEvent)
			ConsumerRecord consumerRecord = aConsumerRecord(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEventPayload)
			depositEventPrecondition.getTaskType(depositEvent) >> TaskType.RECEIVE_ONLY_DEPOSIT_TRANSACTION
		when:
			boolean filterResult = depositEventConsumer.filterAndTransform(depositEvent, consumerRecord, addTaskRequest)
		then:
			filterResult
		and:
			addTaskRequest.type == TaskType.RECEIVE_ONLY_DEPOSIT_TRANSACTION.name()
	}

	def "should not add task if precondition fails"() {
		given:
			AddTaskRequest addTaskRequest = new AddTaskRequest()
			DepositEvent depositEvent = EventFactory.aDepositEvent()
			String depositEventPayload = TestObjectMapper.instance.writeValueAsString(depositEvent)
			ConsumerRecord consumerRecord = aConsumerRecord(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEventPayload)
			depositEventPrecondition.getTaskType(depositEvent) >> TaskType.NONE
		when:
			boolean filterResult = depositEventConsumer.filterAndTransform(depositEvent, consumerRecord, addTaskRequest)
		then:
			!filterResult
		and:
			0 * addTaskRequest.setData(_)
			addTaskRequest.type != TaskType.RECEIVE_ONLY_DEPOSIT_TRANSACTION.name()
	}

	private static ConsumerRecord<String, String> aConsumerRecord(String topic, String value) {
		return new ConsumerRecord<String, String>(topic, 1, 0, null, value)
	}
}
