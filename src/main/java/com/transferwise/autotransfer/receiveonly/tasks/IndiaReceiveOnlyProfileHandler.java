package com.transferwise.autotransfer.receiveonly.tasks;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountDetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.paymentrequest.PaymentRequestsClient;
import com.transferwise.autotransfer.client.selfservice.SelfServiceClient;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.inrorchestrator.client.InrOrchestratorClient;
import com.transferwise.payer.interfaces.PayerValue;
import com.transferwise.paymentrequest.interfaces.PaginatedPaymentRequestList;
import com.transferwise.paymentrequest.interfaces.PaymentRequestValue;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.AUTO_TRANSFER_PAYMENT_REF;

@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
public class IndiaReceiveOnlyProfileHandler extends DefaultReceiveOnlyProfileHandler {

	private final InrOrchestratorClient inrOrchestratorClient;
	private final PaymentRequestsClient paymentRequestsClient;
	private final AccountDetailsClient accountDetailsClient;
	private final SelfServiceClient selfServiceClient;
	private final NotificationService notificationService;
	private final ReceiveOnlyNotificationHandler notificationHandler;
	private static final String SLACK_MESSAGE = "Empty recipient created for profileId=<https://ninjas.transferwise.com/verify/profileVerify/%d|%d>";

	private final Set<TransferAttribute> TRANSFER_ATTRIBUTES =
			Set.of(new TransferAttribute(TransferAttributeType.USER_CANCELLATION.name(),
			                             TransferAttributeValue.FORBIDDEN.name()),
			       new TransferAttribute(TransferAttributeType.INITIATION_FLOW.name(),
			                             TransferAttributeValue.RECEIVE_INR_TRANSFER.name()));

	IndiaReceiveOnlyProfileHandler(AccountDetailsClient accountDetailsClient,
	                               InrOrchestratorClient inrOrchestratorClient,
	                               @Qualifier("cached") PaymentRequestsClient paymentRequestsClient,
	                               SelfServiceClient selfServiceClient, NotificationService notificationService,
								   ReceiveOnlyNotificationHandler notificationHandler) {

		super(accountDetailsClient);
		this.inrOrchestratorClient = inrOrchestratorClient;
		this.paymentRequestsClient = paymentRequestsClient;
		this.accountDetailsClient = accountDetailsClient;
		this.selfServiceClient = selfServiceClient;
		this.notificationService = notificationService;
		this.notificationHandler = notificationHandler;
	}

	@Override
	public boolean handlesProfile(Profile profile) {
		return Country.IN == getProfileAddressCountry(profile);
	}

	@Override
	public Account getPayoutRecipient(Profile profile) {
		return getVerifiedBankAccountForProfile(profile.getId())
				.orElseGet(() -> logAndCreateEmptyAccount(profile));
	}

	@Override
	public Set<TransferAttribute> getAdditionalTransferAttributes(Profile profile) {
		return TRANSFER_ATTRIBUTES;
	}

	@Override
	public void postProcessTransfer(DepositEvent depositEvent, PublicTransferDto createdTransfer) {
		var createdTransferId = createdTransfer.getId();
		try {
			if (!doesLinkedPaymentRequestExistForDeposit(depositEvent)) {
				selfServiceClient.openSelfServiceCase(
						createdTransferId,
						SelfServiceClient.Type.MISSING_PAYMENT_REQUEST,
						new MissingPaymentRequestPayloadDto(depositEvent.getChannel().getReferenceId()));
				notificationHandler.sendSelfServiceNotification(depositEvent, createdTransfer,
                    getVerifiedBankAccountForProfile(depositEvent.getProfileId()).orElse(null));
			} else {
				notificationHandler.sendBorderlessDepositNotification(depositEvent, createdTransfer,
                    getVerifiedBankAccountForProfile(depositEvent.getProfileId()).orElse(null));
			}
		} catch (Exception ex) {
			log.error("Error post-processing auto-transfer created transfer with id {}", createdTransferId, ex);
		}
	}

	@Override
	public String getPaymentReference(DepositEvent depositEvent) {
		PayerValue payer = null;
		try {
			payer = fetchLinkedPaymentRequest(depositEvent)
					.flatMap(pr -> paymentRequestsClient.fetchPayer(depositEvent.getProfileId(), UUID.fromString(pr.getPayer().getId())))
					.orElse(null);
		} catch (Exception ex) {
			log.error("Error fetching payer from payment-request service for profile={}. Defaulting payment reference to {}", depositEvent.getProfileId(), AUTO_TRANSFER_PAYMENT_REF, ex);
		}

		return getPaymentReference(payer);
	}

	private Optional<Account> getVerifiedBankAccountForProfile(Long profileId) {
		try {
			var verifiedAccountRecord = inrOrchestratorClient.getVerifiedAccountForProfile(profileId).blockOptional();
			if (verifiedAccountRecord.isEmpty() || !verifiedAccountRecord.get().isSuccessful()) {
				log.info("Got empty verified account from inr-orchestrator for profile {}", profileId);
				return Optional.empty();
			}

			var account = accountDetailsClient.getAccount(verifiedAccountRecord.get().getVerifiedAccountId());
			if (account == null) {
				log.info("Got empty response from ADS for verified account with id {}",
				         verifiedAccountRecord.get().getVerifiedAccountId());
				return Optional.empty();
			}

			return Optional.of(account);
		} catch (Exception ex) {
			log.error("Unable to fetch verified bank account for profile {}", profileId, ex);
			return Optional.empty();
		}
	}

	private boolean doesLinkedPaymentRequestExistForDeposit(DepositEvent depositEvent) {
		return fetchLinkedPaymentRequest(depositEvent).isPresent();
	}

	private Optional<PaymentRequestValue> fetchLinkedPaymentRequest(DepositEvent depositEvent) {
		return paymentRequestsClient.fetchLinkedPaymentRequests(
            depositEvent.getProfileId(), depositEvent.getChannel().getName(), depositEvent.getChannel().getReferenceId())
            .map(PaginatedPaymentRequestList::getContent)
            .filter(CollectionUtils::isNotEmpty)
            .map(c -> c.get(0));
	}

	private Account logAndCreateEmptyAccount(Profile profile) {
		String message = String.format(SLACK_MESSAGE, profile.getId(), profile.getId());
		notificationService.notify(Notification.builder()
						.username("auto-transfer")
						.channel("#receive-only-monitoring")
						.text(message)
						.build());
		return getOrCreateEmptyRecipient(profile, SiteCurrency.INR);
	}

	@Data
	public static class MissingPaymentRequestPayloadDto {
		@JsonProperty("depositId")
		private final String channelReferenceId;
	}

	private static String getPaymentReference(PayerValue payer) {
		return payer != null && StringUtils.isNotBlank(payer.getName()) ? sanitizePayerName(payer.getName()) : AUTO_TRANSFER_PAYMENT_REF;
	}

    private static String sanitizePayerName(String payerName) {
        // Regex based on https://github.com/transferwise/webapp/blob/master/tw-web/grails-app/controllers/com/transferwise/fx/api/ApiPaymentController.groovy#L1914
        return Normalizer.normalize(payerName, Normalizer.Form.NFD).replaceAll("[^a-zA-Z0-9- ]", "");
    }
}
