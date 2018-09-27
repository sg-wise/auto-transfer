package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.ClientException;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.autotransfer.client.payin.RestPayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.infrastructure.pipeline.step.PipelineStep;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.common.domain.Country;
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
		try {
			if (event instanceof DepositEvent) processDepositEvent((DepositEvent) event);
			else log.error("Pipeline cannot process with this type of event");
		} catch (ClientException ce) {
			log.error("Client error happened in pipeline processing");
			ce.print();
		}
	}

	public void processDepositEvent(DepositEvent event) {

		Optional<Profile> profile = profileClient.getProfileById(6L); //event.getProfileId());


		if(!profile.isPresent()) {
			log.error("Profile unknown");
		}

		 Profile userProfile = profile.get();

		Country countryForProfile = Country.valueOf(userProfile.getAddress().getCountryIso2Code().toUpperCase());

		if(balanceClient.isReceiveOnlyCountry(countryForProfile)) {

			// How to extend to other currencies to send to?
			Long defaultRecipientId = ninjasClient.getDefaultRecipientForUser(userProfile.getUserId(), SiteCurrency.INR);

			Long transferId = transferClient.createTransfer(event, defaultRecipientId);

			log.info("New payment created id:{}", transferId);

			restPayinServiceClient.makePayment(transferId);
		}
	}

}
