package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.model.notification.AmountInformationPayload;
import com.transferwise.autotransfer.model.notification.BorderlessDepositNotificationPayload;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.model.notification.InvalidAmountCancellationNotificationPayload;
import com.transferwise.autotransfer.model.notification.MissingPaymentRequestSelfServiceNotificationPayload;
import com.transferwise.profile.interfaces.BusinessProfile;
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyNotificationHandler {
	public static final TransferAttribute BANK_DETAILS_PAYMENT_ATTRIBUTE = new TransferAttribute(
			TransferAttributeType.INITIATION_FLOW.name(),
			TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()
	);
	public static final TransferAttribute INCOMING_DEPOSIT_ATTRIBUTE = new TransferAttribute(
			TransferAttributeType.TRANSFER_TYPE.name(),
			TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()
	);
	private static final String SELF_SERVICE_NOTIFICATION_ID = "self-service-balance-payment-request";
	private static final String BORDERLESS_DEPOSIT_NOTIFICATION_ID = "borderless-money-received-inr";
    private static final String INVALID_AMOUNT_CANCELLATION_NOTIFICATION_ID = "transfer-invalid-inr-cancelled";
	private final INotificationServiceClient kafkaNotificationClient;
	private final NinjasClient ninjasClient;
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
		var payload = createSelfServiceNotificationCommand(depositEvent, transfer, senderName.orElse(null), verifiedAccount);
		kafkaNotificationClient.sendNotification(payload);
	}

	// Logic based on https://github.com/transferwise/balance/blob/master/balance-service/src/main/java/com/transferwise/balance/application/task/handler/NotifyCustomerAboutMoneyReceivedTaskHandler.java
	public void sendBorderlessDepositNotification(DepositEvent depositEvent, PublicTransferDto transfer, Account verifiedAccount) {
		var depositTransfer = getTransferFromDepositEvent(depositEvent);
		if (depositTransfer.isEmpty()) {
			log.info("Failed to derive transfer: {} from deposit event. Skipping notification", depositEvent.getChannel().getReferenceId());
			return;
		}
        var senderName = getSenderNameFromDepositEvent(depositEvent, depositTransfer.get());
		kafkaNotificationClient.sendNotification(createBorderlessBankDepositNotification(depositEvent, depositTransfer.get(),
				senderName.orElse(null), transfer.getUser(), verifiedAccount));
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
            .senderName(senderName.orElse(null))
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
            return ninjasClient.getSenderName(transferId.get());
        }
        var sender = profileClient.getProfileById(depositTransfer.getProfileId());
        return getSenderNameFromProfile(sender);
	}

	private Optional<TransferDto> getTransferFromDepositEvent(DepositEvent depositEvent) {
		var transferId = ReceiveOnlyUtil.getTransferIdFromDepositEvent(depositEvent);
		if (transferId.isPresent()) {
			return transferClient.findById(transferId.get());
		}
		return Optional.empty();
	}

	private boolean isBankDepositTransfer(TransferDto transferDto) {
		var transferAttributes = getTransferAttributesFromTransferDto(transferDto);
		var matchesIncomingDepositAttribute = transferAttributes.containsKey(INCOMING_DEPOSIT_ATTRIBUTE.getType()) &&
				transferAttributes.get(INCOMING_DEPOSIT_ATTRIBUTE.getType()).equals(INCOMING_DEPOSIT_ATTRIBUTE.getValue());
		var matchesBankDepositAttribute = transferAttributes.containsKey(BANK_DETAILS_PAYMENT_ATTRIBUTE.getType()) &&
				transferAttributes.get(BANK_DETAILS_PAYMENT_ATTRIBUTE.getType()).equals(BANK_DETAILS_PAYMENT_ATTRIBUTE.getValue());
		return matchesIncomingDepositAttribute || matchesBankDepositAttribute;
	}

	private Map<String, String> getTransferAttributesFromTransferDto(TransferDto transferDto) {
		return transferDto.getAttributes().stream()
				.collect(Collectors.toMap(TransferAttributeDto::getType, TransferAttributeDto::getValue, (c1, c2) -> c1));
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
