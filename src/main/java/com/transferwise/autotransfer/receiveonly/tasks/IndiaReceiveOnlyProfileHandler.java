package com.transferwise.autotransfer.receiveonly.tasks;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountDetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.inrorchestrator.InrOrchestratorClientInt;
import com.transferwise.autotransfer.client.selfservice.SelfServiceClient;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.inrorchestrator.interfaces.response.BaseResponse;
import com.transferwise.inrorchestrator.interfaces.response.PayoutInfoResponse;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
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
	private final InrOrchestratorClientInt inrOrchestratorClient;
	private final AccountDetailsClient accountDetailsClient;
	private final SelfServiceClient selfServiceClient;
	private final NotificationService notificationService;
	private final ReceiveOnlyNotificationHandler notificationHandler;
	private static final String SLACK_MESSAGE = "Empty recipient created for profileId=<https://ninjas.transferwise.com/verify/profileVerify/%d|%d>";
    private static final String SENDER_COUNTRY_HIGH_RISK_ERROR = "Sender country cannot be a high risk fatf country";

	private final Set<TransferAttribute> TRANSFER_ATTRIBUTES =
			Set.of(new TransferAttribute(TransferAttributeType.USER_CANCELLATION.name(),
			                             TransferAttributeValue.FORBIDDEN.name()),
			       new TransferAttribute(TransferAttributeType.INITIATION_FLOW.name(),
			                             TransferAttributeValue.RECEIVE_INR_TRANSFER.name()));

	IndiaReceiveOnlyProfileHandler(AccountDetailsClient accountDetailsClient,
                                   @Qualifier("cached") InrOrchestratorClientInt inrOrchestratorClient,
	                               SelfServiceClient selfServiceClient, NotificationService notificationService,
								   ReceiveOnlyNotificationHandler notificationHandler) {

		super(accountDetailsClient);
		this.inrOrchestratorClient = inrOrchestratorClient;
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
    public String getPaymentReference(DepositEvent depositEvent) {
        return fetchPayoutInfo(depositEvent)
            .filter(BaseResponse::isSuccessful)
            .filter(payoutInfoResponse -> StringUtils.isNotBlank(payoutInfoResponse.getSenderName()))
            .map(PayoutInfoResponse::getSenderName)
            .orElse(AUTO_TRANSFER_PAYMENT_REF);
    }

	@Override
	public void postProcessTransfer(DepositEvent depositEvent, PublicTransferDto createdTransfer) {
		var createdTransferId = createdTransfer.getId();
		try {
			if (shouldOpenSelfService(depositEvent)) {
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

    private Optional<Account> getVerifiedBankAccountForProfile(Long profileId) {
		try {
			var verifiedAccountRecord = inrOrchestratorClient.getVerifiedAccountForProfile(profileId);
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

	private boolean shouldOpenSelfService(DepositEvent depositEvent) {
		var payoutInfo = fetchPayoutInfo(depositEvent);
        // Sender country being FATF high risk error isn't fixable by customer, so we shouldn't open a self-service
        return payoutInfo.map(payoutInfoResponse ->
                !payoutInfoResponse.isSuccessful() && !SENDER_COUNTRY_HIGH_RISK_ERROR.equals(payoutInfoResponse.getMessage())
        ).orElse(true);
    }

	private Optional<PayoutInfoResponse> fetchPayoutInfo(DepositEvent depositEvent) {
        var depositTransferId = ReceiveOnlyUtil.getTransferIdFromDepositEvent(depositEvent).orElseThrow(
            () -> new IllegalArgumentException("missing deposit transfer id in payload for profile = " + depositEvent.getProfileId())
        );
        // Hardcoding payout transfer id as we don't use the data affected by it
		return inrOrchestratorClient.getOpgspPayoutReportingInfoForTransfer(depositEvent.getProfileId(), 1L, depositTransferId);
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
}
