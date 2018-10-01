package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.ClientException;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.autotransfer.client.payin.RestPayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.infrastructure.pipeline.step.PipelineStep;
import com.transferwise.autotransfer.utility.CountryCurrencyMap;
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
		} catch (Exception e) {
			e.getMessage();
		}
	}

	public void processDepositEvent(DepositEvent event) {

		Profile userProfile = getProfileFromClient(event.getProfileId());

		Country countryForProfile = Country.valueOf(userProfile.getAddress().getCountryIso2Code().toUpperCase());

		if(isCountryEnabledForReceiveOnlyInBalance(countryForProfile)) {

			SiteCurrency targetCurrencyForProfile = getTargetCurrencyForProfile(userProfile);

			Long defaultRecipientId = getDefaultRecipientForCurrency(userProfile.getUserId(), targetCurrencyForProfile);

			Long transferId = createTransferForDepositEvent(event, defaultRecipientId, targetCurrencyForProfile, userProfile.getUserId());

			log.info("New payment created id:{}", transferId);

			createPayinWithBalanceForTransfer(transferId);
		}
	}

	private SiteCurrency getTargetCurrencyForProfile(Profile profile) {
		Country countryForProfile = Country.valueOf(profile.getAddress().getCountryIso2Code().toUpperCase());
		return CountryCurrencyMap.getCurrencyForCountry(countryForProfile);
	}

	private boolean isCountryEnabledForReceiveOnlyInBalance(Country countryForProfile) {
		//  Enable later : This will be disabled for IN now
		return true; //return balanceClient.isCountryReceiveOnlyEligible(countryForProfile);
	}

	private Profile getProfileFromClient(Long profileId) {
		Optional<Profile> profile = profileClient.getProfileById(profileId);

		if(!profile.isPresent()) {
			log.error("Profile unknown for id: {}", profileId);
		}
		return profile.get();
	}

	private Long getDefaultRecipientForCurrency(Long userId, SiteCurrency currency) {
		// return 13692951L;
		return ninjasClient.getDefaultRecipientForUser(userId, currency);
	}

	private Long createTransferForDepositEvent(DepositEvent event, Long recipientId, SiteCurrency targetCurrency, Long userId) {
		return transferClient.createTransfer(event, recipientId, targetCurrency, userId);
	}

	private void createPayinWithBalanceForTransfer(Long transferId) {
		restPayinServiceClient.makePayment(transferId);
	}

}
