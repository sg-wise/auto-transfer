package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.utility.CountryCurrencyMap;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.profile.interfaces.Profile;
import io.micrometer.core.annotation.Timed;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

import static com.transferwise.autotransfer.client.quote.QuoteClient.QuoteResponse;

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

	@Autowired
	NotificationService notificationService;

	@Autowired
	MeterRegistry meterRegistry;

	@Override
	public void process(StepEvent event, UUID transferId) {
		if (event instanceof DepositEvent) {
			processDepositEvent((DepositEvent) event, transferId);
		} else {
			log.error("Pipeline cannot process with this type of event");
		}
	}

	@Timed(value = "auto-transfer.processing.time")
	public void processDepositEvent(DepositEvent event, UUID transferId) {
		meterRegistry.counter("depositEvent", "processed", "false").increment();

		if(isCountryEnabledForReceiveOnlyInBalance(event.getProfileId())) {


			log.info("New deposit event for receive_only account for profile:{}", event.getProfileId());

			Profile userProfile = getProfileFromClient(event.getProfileId());

			SiteCurrency targetCurrencyForProfile = getTargetCurrencyForProfile(userProfile);

			log.info("Target currency:{} selected for auto transfer for profile:{}", targetCurrencyForProfile.getCode(), event.getProfileId());

			Recipient defaultRecipient = getDefaultRecipientForCurrency(userProfile.getUserId(), targetCurrencyForProfile);

			log.info("Default recipient:{} selected for auto transfer for profile:{}", defaultRecipient.getId(), event.getProfileId());

			verifyRecipientOwnership(defaultRecipient, userProfile);

			QuoteResponse quoteResponse = getQuote(event.getAmount().getCurrency(),
					targetCurrencyForProfile, event.getAmount().getValue(), userProfile);

			log.info("Quote successfully created with id:{} created for amount:{} from:{} to:{} for profile:{}",
					quoteResponse.getId(),
					event.getAmount().getValue(),
					event.getAmount().getCurrency().getCode(),
					targetCurrencyForProfile.getCode(),
					defaultRecipient.getId(), userProfile.getId());

			Long createdTransferId = createTransferForDepositEvent(quoteResponse, defaultRecipient, userProfile.getUserId(), transferId);

			log.info("New transfer created with id:{} for profile", createdTransferId, userProfile.getId());

			createPayinWithBalanceForTransfer(createdTransferId);

			log.info("Auto Transfer has been successfully funded with balance for transferId:{}", createdTransferId);

			notifyOnSlack(userProfile.getUserId(), userProfile.getId(), defaultRecipient.getId(), quoteResponse.getId(),
					transferId, createdTransferId, event.getAmount().getValue(), event.getAmount().getCurrency(), targetCurrencyForProfile);
			log.info("Auto Transfer has been successfully funded with balance for transferId:{}", transferId);

			meterRegistry.counter("depositEvent", "processed", "true").increment();

			meterRegistry.counter("autoTransfer", "created", "true").increment();
		} else {
			log.info("Received task for profile ineligible for auto transfer profileId:{}", event.getProfileId());
		}
	}

	private void notifyOnSlack(long userId, long profileId, Long recipiendId, String quoteId, UUID transferId, Long createdTransferId,
	                           BigDecimal amount, SiteCurrency sourceCurrency, SiteCurrency targetCurrency) {
		String slackMessage = String.format("Transfer successfully created for User %s\nProfile %d\nRecipient %d\n Quote %s\n" +
						"Transfer Id %s\n Transaction %s\nAmount %s From-%s - To-%s",
			getUserString(userId),
			profileId,
			recipiendId,
			quoteId,
			transferId,
			getTransferString(createdTransferId),
			amount,
			sourceCurrency,
			targetCurrency);
		notificationService.notify(slackMessage);
	}

	private String getUserString(long userId) {
		return String.format("<https://ninjas.transferwise.com/ninjas2/#/account/%d|%d>", userId, userId);
	}

	private String getTransferString(long transferId) {
		return String.format("<https://ninjas.transferwise.com/ninjas2/#/transfer/%d|%d>", transferId, transferId);
	}

	private void verifyRecipientOwnership(Recipient defaultRecipient, Profile profile) {
		if(!defaultRecipient.isOwnRecipient() || !defaultRecipient.getOwnerProfileId().equals(profile.getId()) ||
				!defaultRecipient.getOwnerUserId().equals(profile.getUserId())) {
			throw new OwnershipException(defaultRecipient, profile);
		}
	}

	private QuoteResponse getQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile) {

		return quoteClient.newQuote(sourceCurrency, targetCurrency, amount, profile);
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

	private Long createTransferForDepositEvent(QuoteResponse quoteResponse, Recipient recipient, Long userId, UUID transferId) {
		return transferClient.createTransfer(quoteResponse, recipient, userId, transferId);
	}

	private void createPayinWithBalanceForTransfer(Long transferId) {
		restPayinServiceClient.makePayment(transferId);
	}

}
