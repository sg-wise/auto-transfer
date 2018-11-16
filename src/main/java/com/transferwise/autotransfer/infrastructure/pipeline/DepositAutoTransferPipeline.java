package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.utility.CountryCurrencyMap;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

import static com.transferwise.autotransfer.client.quote.QuoteClient.*;

@Component
@Slf4j
public class DepositAutoTransferPipeline implements AutoTransferPipeline {

	@Autowired
	TransferClient transferClient;

	@Autowired
	NinjasClient ninjasClient;

	@Autowired
	QuoteClient quoteClient;

	@Autowired
	PayinServiceClient restPayinServiceClient;

	@Autowired
	@Qualifier("cached")
	BalanceClient balanceClient;

	@Autowired
	@Qualifier("cached")
	ProfileClient profileClient;

	@Override
	public void process(StepEvent event) {
		if (event instanceof DepositEvent) {
			processDepositEvent((DepositEvent) event);
		} else {
			log.error("Pipeline cannot process with this type of event");
		}
	}

	public void processDepositEvent(DepositEvent event) {
		if(isCountryEnabledForReceiveOnlyInBalance(event.getProfileId())) {

			Profile userProfile = getProfileFromClient(event.getProfileId());

			SiteCurrency targetCurrencyForProfile = getTargetCurrencyForProfile(userProfile);

			Recipient defaultRecipient = getDefaultRecipientForCurrency(userProfile.getUserId(), targetCurrencyForProfile);

			verifyRecipientOwnership(defaultRecipient, userProfile);

			QuoteResponse quoteResponse = getQuote(event.getAmount().getCurrency(),
					targetCurrencyForProfile, event.getAmount().getValue());

			Long transferId = createTransferForDepositEvent(quoteResponse, defaultRecipient, userProfile.getUserId());

			log.info("New payment created id:{}", transferId);

			createPayinWithBalanceForTransfer(transferId);
		}
	}

	private void verifyRecipientOwnership(Recipient defaultRecipient, Profile profile) {
		if(!defaultRecipient.isOwnRecipient() || !defaultRecipient.getOwnerProfileId().equals(profile) ||
				!defaultRecipient.getOwnerUserId().equals(profile.getUserId()) ||
				defaultRecipient.getCountryIso2Code().equals(profile.getAddress().getCountryIso2Code())) {
			throw new OwnershipException();
		}
	}

	private QuoteResponse getQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount) {

		return quoteClient.newQuote(sourceCurrency, targetCurrency, amount);
	}

	private SiteCurrency getTargetCurrencyForProfile(Profile profile) {
		Country countryForProfile = Country.valueOf(profile.getAddress().getCountryIso2Code().toUpperCase());
		return CountryCurrencyMap.getCurrencyForCountry(countryForProfile);
	}

	private boolean isCountryEnabledForReceiveOnlyInBalance(Long profileId) {
		return balanceClient.isProfileReceiveOnlyEligible(profileId);
	}

	private Profile getProfileFromClient(Long profileId) {
		return profileClient.getProfileById(profileId);
	}

	private Recipient getDefaultRecipientForCurrency(Long userId, SiteCurrency currency) {
		return ninjasClient.getDefaultRecipientForUser(userId, currency);
	}

	private Long createTransferForDepositEvent(QuoteResponse quoteResponse, Recipient recipient, Long userId) {
		return transferClient.createTransfer(quoteResponse, recipient, userId);
	}

	private void createPayinWithBalanceForTransfer(Long transferId) {
		restPayinServiceClient.makePayment(transferId);
	}

}
