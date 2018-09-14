package com.transferwise.autotransfer.tasks;

import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.tasks.ITasksService;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;

@Slf4j
public class DepositEventConsumer extends KafkaToTaskConsumer<DepositEvent> {

	@Override
	public String getChannelName() {
		return "balance.transactionStep.deposit";
	}

	@Override
	public Class<DepositEvent> getMessageType() {
		return DepositEvent.class;
	}

	@Override
	public boolean filterAndTransform(DepositEvent event, ConsumerRecord<String, String> record, ITasksService.AddTaskRequest taskRequest) {
		log.info("Transforming deposit event to deposit task");
		taskRequest
				.setDataString(record.value())
				.setType(TaskType.DEPOSIT_TRANSACTION.name());
		return true;
	}
}
