package com.transferwise.autotransfer.service.messaging;

import com.transferwise.autotransfer.DepositTaskProcessor;
import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.balance.api.event.DepositEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.stream.annotation.EnableBinding;
import org.springframework.cloud.stream.annotation.StreamListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

@Component
@EnableBinding(BalanceServiceChannels.class)
@Slf4j
public class BalanceDepositConsumer {

	@Qualifier("balance_deposit_pipeline")
	private AutoTransferPipeline pipiline;

	@StreamListener(BalanceServiceChannels.BALANCE_DEPOSIT_EVENT)
	public void process(Message<DepositEvent> message) {

		try {
				DepositEvent event = message.getPayload();
				log.info("Received balance deposit event with accNo {} amount {}  profileId{}", event.getAccountId(), event.getAmount(),
						event.getProfileId());
				pipiline.process(event);

		} catch (Exception ex) {
			log.error("Exception while processing message Deposit Event", ex);
		} finally {
			Acknowledgment acknowledgment = message.getHeaders().get(KafkaHeaders.ACKNOWLEDGMENT, Acknowledgment.class);
			if (acknowledgment != null) {
				acknowledgment.acknowledge();
			} else {
				log.error("Failed to acknowledge message with Id {}, timestamp {}.", message.getHeaders().getId(), message.getHeaders().getTimestamp());
			}
		}
	}
}
