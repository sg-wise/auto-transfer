package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.ClientException;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.model.notification.AmountInformationPayload;
import com.transferwise.autotransfer.model.notification.BorderlessDepositNotificationPayload;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.model.notification.InvalidAmountCancellationNotificationPayload;
import com.transferwise.autotransfer.model.notification.MissingPaymentRequestSelfServiceNotificationPayload;
import com.transferwise.autotransfer.util.BorderlessDepositUtil;
import com.transferwise.profile.interfaces.BusinessProfile;
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.util.Strings;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyNotificationHandler {

    private static final TransferAttributeDto BANK_DETAILS_PAYMENT_ATTRIBUTE = TransferAttributeDto.builder()
        .type(TransferAttributeType.INITIATION_FLOW.name())
        .value(TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name())
        .build();
    private static final TransferAttributeDto INCOMING_DEPOSIT_ATTRIBUTE = TransferAttributeDto.builder()
        .type(TransferAttributeType.TRANSFER_TYPE.name())
        .value(TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name())
        .build();

	private static final String SELF_SERVICE_NOTIFICATION_ID = "self-service-balance-payment-request";
	private static final String BORDERLESS_DEPOSIT_NOTIFICATION_ID = "borderless-money-received-inr";
    private static final String INVALID_AMOUNT_CANCELLATION_NOTIFICATION_ID = "transfer-invalid-inr-cancelled";
	private final INotificationServiceClient kafkaNotificationClient;
	private final PayinServiceClient payinServiceClient;
    @Qualifier("cached")
    private final ProfileClient profileClient;
	private final TransferClient transferClient;

	public void sendSelfServiceNotification(DepositEvent depositEvent, PublicTransferDto transfer, Account verifiedAccount) {
        var depositTransfer = getTransferFromDepositEvent(depositEvent);
        if (depositTransfer.isEmpty()) {
            log.info("Failed to derive transfer: {} from deposit event. Skipping notification", depositEvent.getChannel().getReferenceId());
            return;
        }
		var senderName = getSenderNameFromDepositEvent(depositEvent, depositTransfer.get());
		var payload = createSelfServiceNotificationCommand(depositEvent, transfer, senderName.orElse(Strings.EMPTY), verifiedAccount);
		kafkaNotificationClient.sendNotification(payload);
	}

	// Logic based on https://github.com/transferwise/balance/blob/master/balance-service/src/main/java/com/transferwise/balance/application/task/handler/NotifyCustomerAboutMoneyReceivedTaskHandler.java
	public void sendBorderlessDepositNotification(DepositEvent depositEvent, PublicTransferDto transfer, Account verifiedAccount, String senderName) {
		var depositTransfer = getTransferFromDepositEvent(depositEvent);
		if (depositTransfer.isEmpty()) {
			log.info("Failed to derive transfer: {} from deposit event. Skipping notification", depositEvent.getChannel().getReferenceId());
			return;
		}
        if (StringUtils.isEmpty(senderName)) {
            // ideally shouldn't happen since the sender name is determined by inr-orchestrator
            // which is already validated to be non-null, but adding this log just in case
           log.warn("Sender name is empty for deposit transfer id = {}", depositTransfer.get().getId());
        }
		kafkaNotificationClient.sendNotification(createBorderlessBankDepositNotification(depositEvent, depositTransfer.get(),
				senderName, transfer.getUser(), verifiedAccount));
	}

    public void sendInvalidAmountCancellationNotification(DepositEvent depositEvent, TransferDto depositTransfer, String amountLimitType,
                                                          AmountInformationPayload amountLimit) {
        kafkaNotificationClient.sendNotification(createInvalidAmountCancellationNotification(depositEvent, depositTransfer, amountLimitType,
            amountLimit));
    }

	private CreateMessageCommand createSelfServiceNotificationCommand(DepositEvent depositEvent, PublicTransferDto transfer, String senderName,
                                                                      Account verifiedAccount) {
		var payload = MissingPaymentRequestSelfServiceNotificationPayload.builder()
				.sender(MissingPaymentRequestSelfServiceNotificationPayload.SenderInformation.builder().name(senderName).build())
                .transferId(transfer.getId())
				.transfer(MissingPaymentRequestSelfServiceNotificationPayload.TransferInformation.builder()
						.source(AmountInformationPayload.builder()
								.amount(depositEvent.getTarget().getAmount().getValue())
								.currency(depositEvent.getTarget().getAmount().getCurrency().getAlpha3Code())
								.build())
						.build())
                .accountNoMasked(getAccountNumberMasked(verifiedAccount))
				.build();
		return CreateMessageCommand.builder()
				.id(UUID.nameUUIDFromBytes(depositEvent.getTransactionId().toString().getBytes()).toString())
				.notificationId(SELF_SERVICE_NOTIFICATION_ID)
				.profileId(depositEvent.getProfileId())
				.userId(transfer.getUser())
				.payload(payload)
				.build();
	}

	private CreateMessageCommand createBorderlessBankDepositNotification(DepositEvent depositEvent, TransferDto depositTransfer,
                                                                         String senderName, Long userId, Account verifiedAccount) {
		var payload = BorderlessDepositNotificationPayload.builder()
				.transferId(depositTransfer.getId())
				.senderName(senderName)
                .money(AmountInformationPayload.builder()
                        .currency(depositEvent.getSource().getAmount().getCurrency().getAlpha3Code())
                        .amount(depositEvent.getSource().getAmount().getValue())
                        .build())
				.moneyReceived(AmountInformationPayload.builder()
						.currency(depositEvent.getTarget().getAmount().getCurrency().getAlpha3Code())
						.amount(depositEvent.getTarget().getAmount().getValue())
						.build())
				.fee(AmountInformationPayload.builder()
						.currency(depositEvent.getFee().getTotal().getCurrency().getAlpha3Code())
						.amount(depositEvent.getFee().getTotal().getValue())
						.build())
				.reference(depositTransfer.getPaymentReference())
                .accountNoMasked(getAccountNumberMasked(verifiedAccount))
				.build();
		return CreateMessageCommand.builder()
				.id(UUID.nameUUIDFromBytes(depositEvent.getTransactionId().toString().getBytes()).toString())
				.notificationId(BORDERLESS_DEPOSIT_NOTIFICATION_ID)
				.profileId(depositEvent.getProfileId())
				.userId(userId)
				.payload(payload)
				.build();
	}

    private CreateMessageCommand createInvalidAmountCancellationNotification(DepositEvent depositEvent, TransferDto depositTransfer,
                                                                             String amountLimitType, AmountInformationPayload amountLimit) {
        var senderName = getSenderNameFromDepositEvent(depositEvent, depositTransfer);
        var profile = profileClient.getProfileById(depositEvent.getProfileId());
        var payload = InvalidAmountCancellationNotificationPayload.builder()
            .transferId(depositTransfer.getId())
            .senderName(senderName.orElse(Strings.EMPTY))
            .moneyAmount(AmountInformationPayload.builder()
                .currency(depositEvent.getTarget().getAmount().getCurrency().getAlpha3Code())
                .amount(depositEvent.getTarget().getAmount().getValue())
                .build())
            .limitAmount(amountLimit)
            .amountLimit(amountLimitType)
            .sourceCurrency(depositEvent.getTarget().getAmount().getCurrency().getAlpha3Code())
            .build();
        return CreateMessageCommand.builder()
				.id(UUID.nameUUIDFromBytes(depositEvent.getTransactionId().toString().getBytes()).toString())
                .notificationId(INVALID_AMOUNT_CANCELLATION_NOTIFICATION_ID)
                .profileId(depositEvent.getProfileId())
                .userId(profile.getUserId())
                .payload(payload)
                .build();
    }

	private Optional<String> getSenderNameFromDepositEvent(DepositEvent depositEvent, TransferDto depositTransfer) {
		var transferId = ReceiveOnlyUtil.getTransferIdFromDepositEvent(depositEvent);
        if (transferId.isEmpty()) {
            return Optional.empty();
        }
        if (isBankDepositTransfer(depositTransfer)) {
            var senderName = lookUpSenderName(transferId.get(), depositTransfer.getId());
            if (senderName.isEmpty()) {
                log.warn("Sender name is empty for deposit transfer id = {}", depositTransfer.getId());
            }
            return senderName;
        }
        var sender = profileClient.getProfileById(depositTransfer.getProfileId());
        return getSenderNameFromProfile(sender);
	}

    /**
     * A failed lookup reads as no sender name, so it cannot drop the notification or fail the refund that sends it.
     * A rejection, such as a 403 once payin-service stops granting auto-transfer access, repeats on every deposit,
     * so it is logged as an error to be noticed.
     */
    private Optional<String> lookUpSenderName(long transferId, Long depositTransferId) {
        try {
            return payinServiceClient.getSenderName(transferId);
        } catch (RuntimeException e) {
            if (e instanceof ClientException clientException && clientException.isRejected()) {
                log.error("payin-service rejected the sender name lookup for deposit transfer id = {}", depositTransferId, e);
            } else {
                log.warn("Failed to get sender name for deposit transfer id = {}", depositTransferId, e);
            }
            return Optional.empty();
        }
    }

	private Optional<TransferDto> getTransferFromDepositEvent(DepositEvent depositEvent) {
		var transferId = ReceiveOnlyUtil.getTransferIdFromDepositEvent(depositEvent);
		if (transferId.isPresent()) {
			return transferClient.findById(transferId.get());
		}
		return Optional.empty();
	}

	private boolean isBankDepositTransfer(TransferDto transferDto) {
		var matchesIncomingDepositAttribute = BorderlessDepositUtil.transferContainsAttribute(transferDto, INCOMING_DEPOSIT_ATTRIBUTE);
		var matchesBankDepositAttribute = BorderlessDepositUtil.transferContainsAttribute(transferDto, BANK_DETAILS_PAYMENT_ATTRIBUTE);

		return matchesIncomingDepositAttribute || matchesBankDepositAttribute;
	}

	private Optional<String> getSenderNameFromProfile(Profile profile) {
		if (ProfileType.PERSONAL.equals(profile.getType())) {
			var personalProfile = (PersonalProfile) profile;
			var firstName = personalProfile.getFirstName();
			var lastName = personalProfile.getLastName();
			return (firstName == null || lastName == null) ? Optional.empty() : Optional.of(firstName + " " + lastName);
		} else if (ProfileType.BUSINESS.equals(profile.getType())) {
			var businessProfile = (BusinessProfile) profile;
			return Optional.of(businessProfile.getBusinessName());
		}
		return Optional.empty();
	}

    private String getAccountNumberMasked(Account verifiedAccount) {
        if (verifiedAccount == null) {
            return null;
        }
        return verifiedAccount.getAccountNumber().map(accNo -> StringUtils.right(accNo, 4)).orElse(null);
    }
}
