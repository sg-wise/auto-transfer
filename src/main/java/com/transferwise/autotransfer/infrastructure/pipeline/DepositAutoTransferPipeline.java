package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.RestPayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.client.webapp.WebappClient;
import com.transferwise.autotransfer.infrastructure.pipeline.step.PipelineStep;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
public class DepositAutoTransferPipeline implements AutoTransferPipeline {

	@Autowired
	TransferClient transferClient;

	@Autowired
	WebappClient webappClient;

	@Autowired
	RestPayinServiceClient restPayinServiceClient;

	@Autowired
	BalanceClient balanceClient;

	@Autowired
	ProfileClient profileClient;

	@Override
	public List<PipelineStep> getProcessorList() {
		return null;
	}

	@Override
	public void process(StepEvent event) {
		if(event instanceof DepositEvent)
			processDepositEvent((DepositEvent) event);
		else
			log.error("Pipeline cannot process with this type of event");
	}

	public void processDepositEvent(DepositEvent event) {

		Long userId = profileClient.getUserIdForProfile(event.getProfileId());

		Long defaultRecipientId = webappClient.getDefaultRecipientForUser(userId);

		Long transferId = transferClient.createTransfer(event, defaultRecipientId);

		log.info("New payment created id:{}", transferId);

		restPayinServiceClient.makePayment(transferId);
	}

}
