package com.transferwise.autotransfer.client.config;

import com.transferwise.autotransfer.service.messaging.BalanceServiceChannels;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.TaskHandlerAdapter;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class StreamConfiguration {

	@Bean
	public KafkaMessageToTaskConverter depositMesageToTaskConverter() {
		return new KafkaMessageToTaskConverter<>(DepositEvent.class, (event, cr, tr) -> {
			// If you return false, the message will be ignored, no task created. This can be used to filter out messages.
			tr.setDataString(cr.value())
					.setType(BalanceServiceChannels.BALANCE_DEPOSIT_EVENT);
			return true;
		}, new IKafkaMessageHandler.Topic().setAddress(BalanceServiceChannels.BALANCE_DEPOSIT_EVENT).setSuggestedPartitionsCount(4));
	}


}
