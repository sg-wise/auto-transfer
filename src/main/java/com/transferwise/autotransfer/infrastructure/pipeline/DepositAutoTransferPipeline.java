package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.RestPayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.client.webapp.NinjasClient;
import com.transferwise.autotransfer.infrastructure.pipeline.step.PipelineStep;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@Slf4j
public class DepositAutoTransferPipeline implements AutoTransferPipeline {

	@Autowired
	TransferClient transferClient;

	@Autowired
	NinjasClient ninjasClient;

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

		Optional<Profile> profile = profileClient.getProfileById(event.getProfileId());


		if(!profile.isPresent()) {
			log.error("Profile unknown");
		}

		Profile userProfile = profile.get();

		// How to extend to other currencies to send to?
		Long defaultRecipientId = ninjasClient.getDefaultRecipientForUser(userProfile.getUserId(), SiteCurrency.INR);

		Long transferId = transferClient.createTransfer(event, defaultRecipientId);

		log.info("New payment created id:{}", transferId);

		restPayinServiceClient.makePayment(transferId);
	}

}
