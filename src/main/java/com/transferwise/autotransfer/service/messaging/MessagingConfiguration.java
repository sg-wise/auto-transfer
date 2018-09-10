package com.transferwise.autotransfer.service.messaging;

import com.transferwise.autotransfer.client.balance.CachingRestBalanceClient;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.tasks.handler.TaskHandlerAdapter;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;

public class MessagingConfiguration {
	@Autowired
	DepositTaskHandler depositTaskHandler;

	@Autowired
	CachingRestBalanceClient balanceClient;

	@Bean
	public KafkaMessageToTaskConverter processConfirmationsMessageToTaskConverter() {
		return new KafkaMessageToTaskConverter<>(DepositEvent.class, (event, cr, tr) -> {
			// If you return false, the message will be ignored, no task created. This can be used to filter out messages.
			// query init loading cache and see if it belongs to country in auto transfer list
			// TODO: filter country not enabled for auto transfer here to process fewer events
			tr.setDataString(cr.value())
					.setType(BalanceServiceChannels.TaskType.DEPOSIT_TRANSACTION.name());
			return true;
		}, new IKafkaMessageHandler.Topic().setAddress("balance.transactionStep.deposit"));
	}

	@Bean
	public ITaskHandler acceptDepositTaskHandler() {
		return depositTaskHandler.createDepositTaskHandler();
	}
}
