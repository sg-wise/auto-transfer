package com.transferwise.autotransfer.receiveonly.tasks;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.model.AutoTransferCreatedEvent;
import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.service.messaging.notification.SlackNotification;
import com.transferwise.autotransfer.service.messaging.notification.SlackNotificationService;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;
import com.transferwise.payin.interfaces.attempt.ResponseStatus;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.transferwise.transfer.api.RequestStateName;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDepositProcessor {

	@Qualifier("cached")
	private final BalanceClient balanceClient;
	@Qualifier("cached")
	private final ProfileClient profileClient;
	private final PublicTransferClient publicTransferClient;
	private final TransferClient transferClient;
	private final QuoteClient quoteClient;
	private final PayinServiceClient restPayinServiceClient;
	private final IKafkaHelper kafkaHelper;
	private final MeterRegistry meterRegistry;
	private final AutoTransferRepository autoTransferRepository;
	private final JsonConverter jsonConverter;
	private final SlackNotificationService slackNotificationService;

	private final List<ReceiveOnlyProfileHandler> receiveOnlyProfileHandlers;

	private static final String AUTO_TRANSFER_PAYMENT_REF = "auto-transfer";
	private static final String DEPOSIT_CHANNEL_TRANSFER = "TRANSFER";
	private static final String DEPOSIT_EVENT_STEP_ID = "DEPOSIT_EVENT_STEP_ID";
	private static final String DEPOSIT_EVENT_CHANNEL = "DEPOSIT_EVENT_CHANNEL";
	private static final String DEPOSIT_EVENT_CHANNEL_REFERENCE = "DEPOSIT_EVENT_CHANNEL_REFERENCE";

	private static final Set<String> TRANSFER_CANCELLED_STATES =
			Set.of(RequestStateName.CANCEL_INITIATED.name(), RequestStateName.CANCELED_WITH_REFUND.name(), RequestStateName.REFUNDED.name());

	@Transactional
	public void autoTransfer(DepositEvent depositEvent, UUID idempotenceId) {

		log.info("Processing deposit event with stepId:{} for profile:{} for amount:{}",
		         depositEvent.getStepId(), depositEvent.getProfileId(), depositEvent.getTarget().getAmount());

		var profileId = depositEvent.getProfileId();
		if (!balanceClient.isProfileReceiveOnlyEligible(profileId)) {
			log.info("Skip processing, as profile:{} is not RECEIVE_ONLY", depositEvent.getProfileId());
			return;
		}
		if (isDepositDueToTransferCancellation(depositEvent)) {
			log.info("Skip processing deposit event for profile:{} as its refund for cancellation of transfer:{}",
			         depositEvent.getProfileId(), depositEvent.getChannel().getReferenceId());
			return;
		}

		var profile = profileClient.getProfileById(profileId);
		var profileHandler = getApplicableProfileHandler(profile);
		var payoutRecipient = profileHandler.getPayoutRecipient(profile);
		var payoutCurrency = SiteCurrency.findByCode(payoutRecipient.getCurrency());

		var quote = createQuote(getDepositAmount(depositEvent), payoutCurrency, profile);
		var transfer = createTransferFromQuote(
				quote,
				profile.getUserId(),
				payoutRecipient.getId(),
				profileHandler.getAdditionalTransferAttributes(profile),
				idempotenceId);

		profileHandler.postProcessTransfer(depositEvent, transfer);

		log.info("Transfer with id:{} created to handle deposit to RECEIVE_ONLY profile:{}", transfer.getId(), depositEvent.getProfileId());

		payForTransferUsingBalance(transfer.getId());

		persistAutoTransferRecord(depositEvent, transfer.getId());
		sendAutoTransferCreatedEvent(createAutoTransferCreatedEventPayload(depositEvent, transfer));

		notifyAutotransferCreatedOnSlack(depositEvent, transfer);
		meterRegistry.counter("auto_transfer_successfully_created", "type", "receive_only").increment();
		log.info("Processing deposit event with stepId:{} for profile:{} done.", depositEvent.getStepId(), depositEvent.getProfileId());
	}

	private void persistAutoTransferRecord(DepositEvent depositEvent, Long transferId) {
		autoTransferRepository.save(
				AutoTransfer.builder()
				            .sourceEventType(AutoTransfer.SourceEventType.BALANCE_DEPOSIT_EVENT.name())
				            .sourceEventId(depositEvent.getStepId().toString())
				            .sourceEventMetadata(jsonConverter.fromObject(depositEvent))
				            .flowType(AutoTransfer.FlowType.RECEIVE_ONLY_PAYOUT.name())
				            .transferId(transferId)
				            .build());
	}

	private void notifyAutotransferCreatedOnSlack(DepositEvent depositEvent, PublicTransferDto transfer) {
		// temporary logging method - for MVP.
		var message = String.format(
				"Auto-transfer processing deposit with transferId=%s for profile=%d. Withdrawal transfer with id=%d created.",
				depositEvent.getChannel().getReferenceId(),
				depositEvent.getProfileId(),
				transfer.getId());

		slackNotificationService.notify(
				SlackNotification.builder()
				                 .username("auto-transfer")
				                 .channel("#receive-only-monitoring")
				                 .text(message)
				                 .build());
	}

	private boolean isDepositDueToTransferCancellation(DepositEvent depositEvent) {
		var isDepositFromTransfer = DEPOSIT_CHANNEL_TRANSFER.equals(depositEvent.getChannel().getName());
		if(!isDepositFromTransfer) {
			return false;
		}

		var transferId = Long.parseLong(depositEvent.getChannel().getReferenceId());
		var transfer = transferClient.findById(transferId).orElseThrow();

		return TRANSFER_CANCELLED_STATES.contains(transfer.getState());
	}

	private void sendAutoTransferCreatedEvent(AutoTransferCreatedEvent event) {
		kafkaHelper.sendTransactionalJsonMessage(
				KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED,
				event,
				event.getEventId()
        );
	}

	private AutoTransferCreatedEvent createAutoTransferCreatedEventPayload(DepositEvent depositEvent, PublicTransferDto transfer) {
		// TODO: Move it to a factory method outside this class
		return AutoTransferCreatedEvent
				.builder()
				.eventId(UUID.nameUUIDFromBytes(("auto-transfer-created-" + depositEvent.getStepId()).getBytes()).toString())
				.profileId(depositEvent.getProfileId())
				.source(
						AutoTransferCreatedEvent.Source
								.builder()
								.sourceType(AutoTransferCreatedEvent.SourceType.BALANCE_DEPOSIT_EVENT)
								.sourceMetadata(
										Map.of(
												DEPOSIT_EVENT_STEP_ID, depositEvent.getStepId().toString(),
												DEPOSIT_EVENT_CHANNEL, depositEvent.getChannel().getName(),
												DEPOSIT_EVENT_CHANNEL_REFERENCE,
												depositEvent.getChannel().getReferenceId()
										      ))
								.build())
				.createdTransfer(
						AutoTransferCreatedEvent.CreatedTransfer
								.builder()
								.id(transfer.getId())
								.quoteUuid(transfer.getQuoteUuid())
								.sourceCurrency(transfer.getSourceCurrency())
								.targetCurrency(transfer.getTargetCurrency())
								.targetRecipientId(transfer.getTargetAccount())
								.build())
				.build();
	}

	private QuoteClient.QuoteResponse createQuote(MoneyValue depositAmount, SiteCurrency payoutCurrency, Profile profile) {
		return quoteClient.newQuote(depositAmount.getCurrency(), payoutCurrency, depositAmount.getValue(), profile);
	}

	private PublicTransferDto createTransferFromQuote(
			QuoteClient.QuoteResponse quote,
			Long userId,
			Long recipientId,
			Set<TransferAttribute> transferAttributes,
			UUID idempotenceId) {
		return publicTransferClient.createTransfer(
				constructTransferCreationCommand(
						quote,
						userId,
						recipientId,
						new ArrayList<>(transferAttributes)),
				idempotenceId);
	}

	private TransferCreationCommand constructTransferCreationCommand(
			QuoteClient.QuoteResponse quote,
			Long userId,
			Long recipientId,
			List<TransferAttribute> transferAttributes) {

		TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
		transferCreationCommand.setPaymentReference(AUTO_TRANSFER_PAYMENT_REF);
		transferCreationCommand.setRecipientId(recipientId);
		transferCreationCommand.setQuoteUuid(quote.getId());
		transferCreationCommand.setUserId(userId);
		transferCreationCommand.setTransferAttributes(transferAttributes);

		TransferMetadata transferMetadata = new TransferMetadata();
		transferMetadata.setClientId("auto-transfer");

		transferCreationCommand.setTransferMetadata(transferMetadata);

		return transferCreationCommand;
	}

	private MoneyValue getDepositAmount(DepositEvent depositEvent) {
		return depositEvent.getTarget().getAmount();
	}

	private void payForTransferUsingBalance(Long transferId) {
		var result = restPayinServiceClient.makePayment(transferId);
		log.info("Payment attempt result for transfer:{} is {} {}",
		         transferId,
		         result.map(PaymentAttemptResponse::getStatus).orElse(null),
		         result.map(PaymentAttemptResponse::getErrorCode).orElse("")
		        );
		Preconditions.checkArgument(
				result.filter(r -> r.getStatus() != ResponseStatus.REJECTED).isPresent(),
				"Pay-in rejected for transfer");
	}

	private ReceiveOnlyProfileHandler getApplicableProfileHandler(Profile profile) {
		return receiveOnlyProfileHandlers
				.stream()
				.filter(handler -> handler.handlesProfile(profile))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException(
						"No applicable profile handler found for RECEIVE_ONLY profile:" + profile.getId()));
	}
}
