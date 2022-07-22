package com.transferwise.autotransfer.receiveonly.tasks;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.paymentrequest.PaymentRequestClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.model.AutoTransferCreatedEvent;
import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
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
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.AUTO_TRANSFER_PAYMENT_REF;
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_EVENT_CHANNEL;
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_EVENT_CHANNEL_REFERENCE;
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_EVENT_STEP_ID;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDepositAutoTransferProcessor implements ReceiveOnlyDepositProcessor {

	@Qualifier("cached")
	private final ProfileClient profileClient;
	private final PublicTransferClient publicTransferClient;
	private final QuoteClient quoteClient;
	private final PayinServiceClient restPayinServiceClient;
	private final IKafkaHelper kafkaHelper;
	private final MeterRegistry meterRegistry;
	private final AutoTransferRepository autoTransferRepository;
	private final JsonConverter jsonConverter;
	private final NotificationService notificationService;
	private final PaymentRequestClient paymentRequestClient;


	private final List<ReceiveOnlyProfileHandler> receiveOnlyProfileHandlers;

	@Transactional
	public void execute(DepositEvent depositEvent, UUID idempotenceId) {
		autoTransfer(depositEvent, idempotenceId);
	}

	private void autoTransfer(DepositEvent depositEvent, UUID idempotenceId) {

		log.info("Processing deposit event with stepId:{} for profile:{} for amount:{}",
		         depositEvent.getStepId(), depositEvent.getProfileId(), depositEvent.getTarget().getAmount());

		var profileId = depositEvent.getProfileId();
		var profile = profileClient.getProfileById(profileId);
		var profileHandler = getApplicableProfileHandler(profile);
		var payoutRecipient = profileHandler.getPayoutRecipient(profile);
		var payoutCurrency = SiteCurrency.findByCode(payoutRecipient.getCurrency());

		var quote = createQuote(getDepositAmount(depositEvent), payoutCurrency, profile);
		var payer = paymentRequestClient.fetchLinkedPaymentRequestsByStatus(
				depositEvent.getChannel().getName(),
				depositEvent.getChannel().getReferenceId(),
				PaymentRequestClient.Status.COMPLETED)
				.map(PaymentRequestClient.PaginatedPaymentRequestList::getContent)
				.map(Collection::stream)
				.flatMap(Stream::findFirst)
				.flatMap(pr -> paymentRequestClient.fetchPayer(pr.getPayer().getId())).orElse(null);

		var transfer = createTransferFromQuote(
				quote,
				profile.getUserId(),
				payoutRecipient.getId(),
				profileHandler.getAdditionalTransferAttributes(profile),
				idempotenceId,
				payer);

		profileHandler.postProcessTransfer(depositEvent, transfer);

		log.info("Transfer with id:{} created to handle deposit to RECEIVE_ONLY profile:{}", transfer.getId(), depositEvent.getProfileId());

		payForTransferUsingBalance(transfer.getId());

		persistAutoTransferRecord(depositEvent, transfer.getId());
		sendAutoTransferCreatedEvent(createAutoTransferCreatedEventPayload(depositEvent, transfer));

		notifyAutotransferCreatedOnSlack(depositEvent, transfer);
		meterRegistry.counter("auto_transfer_successfully_created", "type", "receive_only");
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
			UUID idempotenceId,
			PaymentRequestClient.PayerValue payer) {
		return publicTransferClient.createTransfer(
				constructTransferCreationCommand(
						quote,
						userId,
						recipientId,
						new ArrayList<>(transferAttributes),
						payer),
				idempotenceId);
	}

	private TransferCreationCommand constructTransferCreationCommand(
			QuoteClient.QuoteResponse quote,
			Long userId,
			Long recipientId,
			List<TransferAttribute> transferAttributes,
			PaymentRequestClient.PayerValue payer) {

		TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
		transferCreationCommand.setPaymentReference(getPaymentReference(payer));
		transferCreationCommand.setRecipientId(recipientId);
		transferCreationCommand.setQuoteUuid(quote.getId());
		transferCreationCommand.setUserId(userId);
		transferCreationCommand.setTransferAttributes(transferAttributes);

		TransferMetadata transferMetadata = new TransferMetadata();
		transferMetadata.setClientId("auto-transfer");

		transferCreationCommand.setTransferMetadata(transferMetadata);

		return transferCreationCommand;
	}

	private String getPaymentReference(PaymentRequestClient.PayerValue payer) {
		return payer != null && StringUtils.isNotBlank(payer.getName()) ? payer.getName() : AUTO_TRANSFER_PAYMENT_REF;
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

	private void notifyAutotransferCreatedOnSlack(DepositEvent depositEvent, PublicTransferDto transfer) {
		// temporary logging method - for MVP.
		var message = String.format(
				"Auto-transfer processing deposit with transferId=%s for profile=%d. Withdrawal transfer with id=%d created.",
				depositEvent.getChannel().getReferenceId(),
				depositEvent.getProfileId(),
				transfer.getId());

		notificationService.notify(
				Notification.builder()
				                 .username("auto-transfer")
				                 .channel("#receive-only-monitoring")
				                 .text(message)
				                 .build());
	}
}
