package com.transferwise.autotransfer.service.messaging.processor;

import com.netflix.discovery.converters.Auto;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.PaymentHandler;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.client.webapp.WebappClient;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.common.utils.ExceptionUtils;
import com.transferwise.profile.client.ProfileClient;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.UUID;


@Slf4j
@Component
public class AutoTransferProcessor implements ISyncTaskProcessor {
	@Autowired
	TransferClient transferClient;

	@Autowired
	WebappClient webappClient;

	@Autowired
	PaymentHandler paymentHandler;

	@Autowired
	BalanceClient balanceClient;

//	@Autowired
//	ProfileClient profileClient;

	@Autowired
	private JsonConverter jsonConverter;

    // TODO: Error Handling and Recovery mechanism using tw task
	public void process(DepositEvent event) {
		// TODO: Metrics - timer for each call made to other services
		Long defaultRecipientId = webappClient.getDefaultRecipientForProfile(event.getProfileId());

		UUID transferId = transferClient.createTransfer(event, defaultRecipientId);

		log.info("New payment created id:{}", transferId);

		paymentHandler.makePayment(transferId);

	}

	@Override
	public ProcessResult process(Task task) {
		ExceptionUtils.runUnchecked(() -> {
			DepositEvent depositEvent = jsonConverter.toObject(task.getData(), DepositEvent.class);
			process(depositEvent);
		});
		return null;
	}
}
