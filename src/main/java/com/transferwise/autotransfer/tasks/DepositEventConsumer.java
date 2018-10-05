package com.transferwise.autotransfer.tasks;

import com.transferwise.autotransfer.service.messaging.BalanceServiceChannels;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.tasks.ITasksService;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Autowired;

@Slf4j
public class DepositEventConsumer extends KafkaToTaskConsumer<DepositEvent, DepositEventPrecondition> {

	@Autowired
	DepositEventPrecondition depositEventPrecondition;

	@Override
	public String getChannelName() {
		return BalanceServiceChannels.BALANCE_CHANNEL_NAME;
	}

	@Override
	public Class<DepositEvent> getMessageType() {
		return DepositEvent.class;
	}

	@Override
	public boolean filterAndTransform(DepositEvent event, ConsumerRecord<String, String> record,
	                                  ITasksService.AddTaskRequest taskRequest, DepositEventPrecondition depositEventPrecondition) {
		log.info("Transforming deposit event to deposit task");
		if(depositEventPrecondition.satisfied(event, depositEventPrecondition))
		taskRequest
				.setDataString(record.value())
				.setType(TaskType.DEPOSIT_TRANSACTION.name());
		return true;
	}
}
