package com.transferwise.autotransfer.receiveonly.tasks;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountDetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.paymentrequest.PaymentRequestClient;
import com.transferwise.autotransfer.client.selfservice.SelfServiceClient;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.inrorchestrator.client.InrOrchestratorClient;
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

import java.util.Optional;
import java.util.Set;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.AUTO_TRANSFER_PAYMENT_REF;

@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
public class IndiaReceiveOnlyProfileHandler extends DefaultReceiveOnlyProfileHandler {

	private final InrOrchestratorClient inrOrchestratorClient;
	private final PaymentRequestClient paymentRequestClient;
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
	                               @Qualifier("cached") PaymentRequestClient paymentRequestClient,
	                               SelfServiceClient selfServiceClient, NotificationService notificationService,
								   ReceiveOnlyNotificationHandler notificationHandler) {

		super(accountDetailsClient);
		this.inrOrchestratorClient = inrOrchestratorClient;
		this.paymentRequestClient = paymentRequestClient;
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
		return getVerifiedBankAccountForProfile(profile)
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
				notificationHandler.sendSelfServiceNotification(depositEvent, createdTransfer);
			} else {
				notificationHandler.sendBorderlessDepositNotification(depositEvent);
			}
		} catch (Exception ex) {
			log.error("Error post-processing auto-transfer created transfer with id {}", createdTransferId, ex);
		}
	}

	@Override
	public String getPaymentReference(DepositEvent depositEvent) {
		PaymentRequestClient.PayerValue payer = null;
		try {
			payer = fetchLinkedPaymentRequest(depositEvent)
					.flatMap(pr -> paymentRequestClient.fetchPayer(pr.getPayer().getId()))
					.orElse(null);
		} catch (Exception ex) {
			log.error("Error fetching payer from payment-request service for profile={}. Defaulting payment reference to {}", depositEvent.getProfileId(), AUTO_TRANSFER_PAYMENT_REF, ex);
		}

		return getPaymentReference(payer);
	}

	private Optional<Account> getVerifiedBankAccountForProfile(Profile profile) {
		try {
			var verifiedAccountRecord = inrOrchestratorClient.getVerifiedAccountForProfile(profile.getId()).blockOptional();
			if (verifiedAccountRecord.isEmpty() || !verifiedAccountRecord.get().isSuccessful()) {
				log.info("Got empty verified account from inr-orchestrator for profile {}", profile.getId());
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
			log.error("Unable to fetch verified bank account for profile {}", profile.getId(), ex);
			return Optional.empty();
		}
	}

	private boolean doesLinkedPaymentRequestExistForDeposit(DepositEvent depositEvent) {
		return fetchLinkedPaymentRequest(depositEvent).isPresent();
	}

	private Optional<PaymentRequestClient.PaymentRequestValue> fetchLinkedPaymentRequest(DepositEvent depositEvent) {
		return paymentRequestClient.fetchLinkedPaymentRequests(
				                           depositEvent.getChannel().getName(),
				                           depositEvent.getChannel().getReferenceId())
		                           .map(PaymentRequestClient.PaginatedPaymentRequestList::getContent)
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

	private static String getPaymentReference(PaymentRequestClient.PayerValue payer) {
		// limit to 15 as a temporary workaround, since webapp has a limitation on 16 chars for payment reference.
		// todo: this will be reverted as soon as webapp is fixed
		return payer != null && StringUtils.isNotBlank(payer.getName()) ? StringUtils.left(payer.getName(), 15) : AUTO_TRANSFER_PAYMENT_REF;
	}
}
