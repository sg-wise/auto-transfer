package com.transferwise.autotransfer.tasks;

import com.transferwise.autotransfer.service.messaging.balancedeposit.BalanceServiceChannels;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.tasks.ITasksService;
import javafx.concurrent.Task;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang.SerializationException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

@Slf4j
@AllArgsConstructor
public class DepositEventConsumer extends KafkaToTaskConsumer<DepositEvent> {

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
	                                  ITasksService.AddTaskRequest taskRequest) {
		try {
			TaskType taskType = depositEventPrecondition.getTaskType(event);
			if (taskType == TaskType.NONE) {
				return false;
			}

			log.info("Transforming deposit event to deposit tasks");
			taskRequest.setDataString(record.value())
					.setTaskId(UUID.randomUUID()) // We will use same UUID for transfer Id idempotence.
					.setType(taskType.name())
					.setSubType(""); // TODO: Add country specific subtype to give more flexibility to retry by country
			// TODO: Add more context to the tasks to make retry on the same context eg: transferId
			return true;
		} catch (SerializationException e) {
			return false;
		}
	}

	@Override
	public boolean isPreconditionSatisfied(DepositEvent event) {
		return depositEventPrecondition.getTaskType(event) != TaskType.NONE;
	}
}
