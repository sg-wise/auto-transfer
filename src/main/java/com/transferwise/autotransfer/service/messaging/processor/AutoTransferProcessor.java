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
    @Override
    public ProcessResult process(Task task) {
	    // TODO: Metrics - timer for each call made to other services

	    log.info("*********** Processing deposit Event **************");


	    DepositEvent event = jsonConverter.toObject(task.getData(), DepositEvent.class);

		return processDepositEvent(event);
    }

    public ProcessResult processDepositEvent(DepositEvent event) {

		Long userId = event.getAccountId(); // check if it is the same ? if not get it fro USerProfle

		Long defaultRecipientId = webappClient.getDefaultRecipientForProfile(event.getProfileId());

		Long transferId = transferClient.createTransfer(event, defaultRecipientId);

		log.info("New payment created id:{}", transferId);

		// Within payin it uses AuthenticationService to get UserId - this is used to get the balance account
	    // TODO: how to get USerId if userId from AuthenticationService is empty ? Can we pass as param ?  We get userId as part of deposit Event
		paymentHandler.makePayment(transferId);
		return null;

	}

}
