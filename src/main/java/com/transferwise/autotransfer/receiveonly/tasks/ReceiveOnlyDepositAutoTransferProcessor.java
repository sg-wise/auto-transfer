package com.transferwise.autotransfer.receiveonly.tasks;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClientException;
import com.transferwise.autotransfer.model.AutoTransferCreatedEvent;
import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;
import com.transferwise.payin.interfaces.attempt.ResponseStatus;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.transferwise.publictransfer.api.TransferStatus;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.discount.client.DiscountClient;
import com.wise.discount.client.domain.DiscountType;
import com.wise.discount.client.domain.discount.AssignmentDetailsDto;
import com.wise.discount.client.domain.discount.CreateFeeCreditDiscountCriteriaDto;
import com.wise.discount.client.domain.discount.CreateFeeCreditDto;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_EVENT_CHANNEL;
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_EVENT_CHANNEL_REFERENCE;
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_EVENT_STEP_ID;
import static com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositTaskProcessor.FEE_CREDITS_FOR_FIRST_TRANSFER;
import static com.transferwise.autotransfer.util.Features.*;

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
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final DiscountClient discountClient;
    private final FeatureServiceClient featureServiceClient;
    private final List<ReceiveOnlyProfileHandler> receiveOnlyProfileHandlers;

    private static final BigDecimal FEE_CREDIT_FOR_SMALL_TRANSFER_IN_POUNDS = new BigDecimal("2.5");
    private static final String FEE_CREDIT_NAMESPACE_UUID  = "c642149a-ed5c-4392-b619-93be6d85a690";
    private static final String FEE_CREDIT_REASON = "Fee credit for first time small amount r.INR transfer";
    private static final String ACTIVE_DISCOUNT_STATUS = "ACTIVE";

    @Transactional
    public void execute(DepositEvent depositEvent, UUID idempotenceId, ProcessingEventType processingEventType) {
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
        if (isEligibleForFirstTimeFeeCredit(profile)) {
            var discountAssignment = discountClient.assign(createFeeCreditRequest(profile)).block();
            if (discountAssignment != null && ACTIVE_DISCOUNT_STATUS.equals(discountAssignment.getStatus())) {
                log.info("[FEE CREDIT] Discount successfully assigned for profileId={}, status={}", profileId, discountAssignment.getStatus());
            } else {
                log.error("[FEE CREDIT] Discount assignment failed for profileId={}", profileId);
                throw new IllegalStateException("Discount assignment failed for profileId={}");
            }
        }
        var quote = createQuote(getDepositAmount(depositEvent), payoutCurrency, profile, payoutRecipient.getId());
        var paymentReference = ReceiveOnlyUtil.sanitizePaymentReference(profileHandler.getPaymentReference(depositEvent));

        PublicTransferDto transfer;
        try {
            transfer = createTransferFromQuote(quote, profile.getUserId(), payoutRecipient.getId(), profileHandler.getAdditionalTransferAttributes(profile), idempotenceId, paymentReference);
        } catch (Exception e) {
            log.info("Error while creating transfer for profileId={}, recipientId={}, error={}", profileId, payoutRecipient.getId(), e.getMessage());
            if (e instanceof TransferClientException && WebClientResponseException.class.isAssignableFrom(e.getCause().getClass())) {
                // checking if the 422 response is due to fraudulent recipient
                log.info("Error WebClientResponse body: {}", ((WebClientResponseException) e.getCause()).getResponseBodyAsString());
            }
            throw e;
        }

        log.info("Transfer with id:{} created to handle deposit to RECEIVE_ONLY profile:{} and user:{}", transfer.getId(), depositEvent.getProfileId(), transfer.getUser());

        profileHandler.postProcessTransfer(depositEvent, transfer);

        // temporarily using feature to control rollout (which will be either enabled or disabled)
        // this code block will be removed after rollout
        if (!isReceiveInrPaymentReferenceCollectionEnabled(profile.getId()) && TransferStatus.INCOMING_PAYMENT_WAITING.equals(transfer.getStatus())) {
            payForTransferUsingBalance(transfer.getId());
        }

        persistAutoTransferRecord(depositEvent, transfer.getId());
        sendAutoTransferCreatedEvent(createAutoTransferCreatedEventPayload(depositEvent, transfer));

        meterRegistry.counter("auto_transfer_successfully_created", "type", "receive_only", "target_ccy", transfer.getTargetCurrency()).increment();
        log.info("Processing deposit event with stepId:{} for profile:{} done. Created transfer:{}", depositEvent.getStepId(), depositEvent.getProfileId(), transfer.getId());
    }

    private boolean isEligibleForFirstTimeFeeCredit(Profile profile) {
        return !autoTransferRepository.existsAutoTransfersByProfileId(profile.getId()) &&
            featureServiceClient.isEnabledForProfile(FEE_CREDITS_FOR_FIRST_TRANSFER, profile.getId());
    }

    private boolean isReceiveInrPaymentReferenceCollectionEnabled(Long profileId) {
        return featureServiceClient.isEnabledForProfile(RECEIVE_INR_PAYMENT_REFERENCE_COLLECTION, profileId);
    }


    private static CreateFeeCreditDto createFeeCreditRequest(Profile profile) {
        return new CreateFeeCreditDto(
            profile.getUserId(),
            UUID.nameUUIDFromBytes((FEE_CREDIT_NAMESPACE_UUID + profile.getId()).getBytes()).toString(),
            new CreateFeeCreditDiscountCriteriaDto(FEE_CREDIT_FOR_SMALL_TRANSFER_IN_POUNDS, 0L),
            DiscountType.FEE_CREDIT.name(),
            profile.getId(),
            FEE_CREDIT_REASON,
            null,
            new AssignmentDetailsDto()
        );
    }

    private void persistAutoTransferRecord(DepositEvent depositEvent, Long transferId) {
        autoTransferRepository.save(
            AutoTransfer.builder()
                .sourceEventType(AutoTransfer.SourceEventType.BALANCE_DEPOSIT_EVENT.name())
                .sourceEventId(depositEvent.getStepId().toString())
                .sourceEventMetadata(jsonConverter.fromObject(depositEvent))
                .flowType(AutoTransfer.FlowType.RECEIVE_ONLY_PAYOUT.name())
                .transferId(transferId)
                .profileId(depositEvent.getProfileId())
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

    private QuoteClient.QuoteResponse createQuote(MoneyValue depositAmount, SiteCurrency payoutCurrency, Profile profile, Long payoutRecipientId) {
        return quoteClient.newQuoteWithRecipient(depositAmount.getCurrency(), payoutCurrency, depositAmount.getValue(), profile, payoutRecipientId, null, QuoteClient.ConfigurationOverrides.noOverrides());
    }

    private PublicTransferDto createTransferFromQuote(
        QuoteClient.QuoteResponse quote,
        Long userId,
        Long recipientId,
        Set<TransferAttribute> transferAttributes,
        UUID idempotenceId,
        String paymentReference) {
        return publicTransferClient.createTransfer(
            constructTransferCreationCommand(
                quote,
                userId,
                recipientId,
                new ArrayList<>(transferAttributes),
                paymentReference),
            idempotenceId);
    }

    private TransferCreationCommand constructTransferCreationCommand(
        QuoteClient.QuoteResponse quote,
        Long userId,
        Long recipientId,
        List<TransferAttribute> transferAttributes,
        String paymentReference) {

        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference(paymentReference);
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
