package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.model.AutoTransferCreatedEvent;
import com.transferwise.autotransfer.model.IndiaInPersonKycDeferredTopupSetupCommand;
import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.LogUtil;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.command.OpenBalanceV4Command;
import com.wise.balance.interfaces.response.AccountResponse;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Task processor for India in-person KYC deferred top-up setup.
 *
 * <p>This processor sets up a deferred (unfunded) top-up transfer for customers undergoing
 * in-person (offline) KYC in India. The transfer is created but <strong>not funded</strong>, so the customer can action/fund it later from Launchpad
 * after completing KYC and receiving their physical card.
 *
 * <h3>Why the balance is opened</h3>
 * <p>A balance in the target currency is opened so that when the customer later actions the
 * paused payment from Launchpad, they see the "Choose how to pay" option.
 *
 * <h3>Processing steps</h3>
 * <ol>
 *   <li>Check if the {@code india-offline-kyc} feature is enabled for the user</li>
 *   <li>Check for an existing auto_transfer record (business-level idempotency)</li>
 *   <li>Open a balance in the target currency (idempotent)</li>
 *   <li>Resolve the balance recipient (with retries and fallback)</li>
 *   <li>Create a quote</li>
 *   <li>Create a transfer (not funded — deferred for later customer action)</li>
 *   <li>Persist the auto_transfer record</li>
 *   <li>Publish the {@code AutoTransferCreated} event</li>
 * </ol>
 *
 * <h3>Transaction management</h3>
 * <p>The tw-tasks framework already opens a DB transaction around {@code process()} when
 * {@link ISyncTaskProcessor#isTransactional(ITask)} returns {@code true} (the default).
 * See {@code TasksProcessingService#processTask} where
 * {@code transactionsHelper.withTransaction().asNew()} wraps both the processor execution and
 * the task state update. The {@code @Transactional} annotation on {@link IndiaInPersonKycDeferredTopupSetupTaskProcessor#process(ITask)} is added
 * for readability; since a transaction already exists, Spring joins it rather than opening a
 * new one.</p>
 *
 * <h3>Idempotency and retry safety</h3>
 * <ul>
 *   <li>{@code endToEndId} is used as the transfer idempotence ID, preventing duplicate transfers on retry</li>
 *   <li>The partial unique index on {@code (profile_id, flow_type, source_event_id)} prevents duplicate records
 *       for the same setup command while still allowing subsequent deferred top-ups on the same profile
 *       (e.g. after an in-person KYC rejection triggers a fresh travel-info submission when customer retries)</li>
 *   <li>All external calls (openBalance, createTransfer) are idempotent</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IndiaInPersonKycDeferredTopupSetupTaskProcessor implements ISyncTaskProcessor {

    private static final String INDIA_OFFLINE_KYC_FEATURE = "india-offline-kyc";
    private static final int RECIPIENT_RESOLVE_MAX_ATTEMPTS = 3;

    private long recipientResolveDelayMs = 1000L;

    private final Features features;
    @Qualifier("cached")
    private final ProfileClient profileClient;
    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final QuoteClient quoteClient;
    private final PublicTransferClient publicTransferClient;
    private final AutoTransferRepository autoTransferRepository;
    private final IKafkaHelper kafkaHelper;
    private static final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    /**
     * Visible for testing — allows tests to set delay to 0 to avoid real sleeping.
     */
    void setRecipientResolveDelayMs(long recipientResolveDelayMs) {
        this.recipientResolveDelayMs = recipientResolveDelayMs;
    }

    @Override
    @Transactional
    public ProcessResult process(ITask task) {
        var command = jsonConverter.toObject(task.getData(), IndiaInPersonKycDeferredTopupSetupCommand.class);

        return LogUtil.wrap(
            "endToEndId", command.getEndToEndId().toString(),
            "profileId", command.getProfileId().toString(),
            "taskId", task.getId().toString(),
            () -> processInternal(command)
        );
    }

    ProcessResult processInternal(IndiaInPersonKycDeferredTopupSetupCommand command) {
        var profileId = command.getProfileId();
        var endToEndId = command.getEndToEndId();

        // Step 1: Feature check
        var profile = profileClient.getProfileById(profileId);
        if (!features.isEnabledForUser(INDIA_OFFLINE_KYC_FEATURE, profile.getUserId())) {
            log.info("india-offline-kyc feature not enabled for userId={}, skipping", profile.getUserId());
            return done();
        }

        // Step 2: Duplicate check (business-level idempotency)
        if (autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(
            profileId, AutoTransfer.FlowType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP.name(), endToEndId.toString())) {
            log.info(
                "auto_transfer record already exists for profileId={}, flowType={}, sourceEventId={}, skipping",
                profileId, AutoTransfer.FlowType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP.name(), endToEndId
            );
            return done();
        }

        // Step 3: Open balance in target currency
        var targetCurrency = SiteCurrency.findByCode(command.getTargetCurrency());
        var openBalanceCommand = new OpenBalanceV4Command(targetCurrency, BalanceTypeValue.STANDARD, null, null, null, null);
        var balance = balanceClient.openBalance(profileId, openBalanceCommand, UUID.randomUUID());
        log.info("Balance opened for profileId={}, currency={}, balanceId={}", profileId, command.getTargetCurrency(), balance.getId());

        // Step 4: Resolve recipient
        var recipientId = resolveRecipientId(balance, profileId);
        log.info("Recipient resolved: recipientId={} for profileId={}", recipientId, profileId);

        // Step 5: Create quote (using target amount — we know the desired amount in target currency)
        var sourceCurrency = SiteCurrency.findByCode(command.getSourceCurrency());
        var quote = quoteClient.newQuoteWithTargetAmount(
            sourceCurrency,
            targetCurrency,
            command.getTargetAmount(),
            profile,
            recipientId,
            QuoteClient.QuoteType.REGULAR,
            QuoteClient.ConfigurationOverrides.noOverrides()
        );
        log.info("Quote created: quoteId={} for profileId={}", quote.getId(), profileId);

        // Step 6: Create transfer (deferred — NOT funded)
        var transfer = createDeferredTransfer(quote, profile.getUserId(), recipientId, endToEndId);
        log.info("Deferred transfer created: transferId={} for profileId={}", transfer.getId(), profileId);

        // Step 7: Persist auto_transfer record
        var autoTransfer = autoTransferRepository.save(
            AutoTransfer.builder()
                .sourceEventType(AutoTransfer.SourceEventType.API_REQUEST.name())
                .sourceEventId(endToEndId.toString())
                .sourceEventMetadata(jsonConverter.fromObject(command))
                .flowType(AutoTransfer.FlowType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP.name())
                .transferId(transfer.getId())
                .profileId(profileId)
                .build()
        );
        log.info("auto_transfer record saved: id={} for profileId={}", autoTransfer.getId(), profileId);

        // Step 8: Publish AutoTransferCreated event
        var event = buildAutoTransferCreatedEvent(command, transfer);
        kafkaHelper.sendTransactionalJsonMessage(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, event, event.getEventId());
        log.info("AutoTransferCreated event published: eventId={} for profileId={}", event.getEventId(), profileId);

        return done();
    }

    /**
     * Resolves the recipient ID for the balance. Recipient creation in balance-service is asynchronous, so the recipientId from {@code openBalance}
     * may initially be null.
     *
     * <p>Resolution order:
     * <ol>
     *   <li>From the {@code openBalance} response</li>
     *   <li>From {@code getBalance} with up to 3 retry attempts</li>
     *   <li>Fallback: from the account-level default recipient via {@code accountByProfileId}</li>
     * </ol>
     */
    private Long resolveRecipientId(BalanceValue balance, Long profileId) {
        // Try from openBalance response
        if (balance.getRecipientId() != null) {
            log.info("Recipient from openBalance: recipientId={}", balance.getRecipientId());
            return balance.getRecipientId();
        }

        // Retry via getBalance (recipient creation is async)
        for (int attempt = 1; attempt <= RECIPIENT_RESOLVE_MAX_ATTEMPTS; attempt++) {
            try {
                Thread.sleep(recipientResolveDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            var refreshedBalance = balanceClient.getBalance(profileId, balance.getId());
            if (refreshedBalance.isPresent() && refreshedBalance.get().getRecipientId() != null) {
                log.info("Recipient from getBalance attempt {}: recipientId={}", attempt, refreshedBalance.get().getRecipientId());
                return refreshedBalance.get().getRecipientId();
            }
            log.info("getBalance attempt {}: recipientId still null for balanceId={}", attempt, balance.getId());
        }

        // Fallback: default account-level recipient
        AccountResponse account = balanceClient.accountByProfileId(profileId);
        if (account != null && account.getRecipientId() != null) {
            log.info("Recipient from accountByProfileId fallback: recipientId={}", account.getRecipientId());
            return account.getRecipientId();
        }

        throw new IllegalStateException("Unable to resolve recipientId for profileId=" + profileId + ", balanceId=" + balance.getId());
    }

    private PublicTransferDto createDeferredTransfer(
        QuoteClient.QuoteResponse quote, Long userId, Long recipientId, UUID endToEndId) {

        var transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setRecipientId(recipientId);
        transferCreationCommand.setQuoteUuid(quote.getId());
        transferCreationCommand.setUserId(userId);
        transferCreationCommand.setTransferAttributes(
            new ArrayList<>(
                List.of(
                    new TransferAttribute(
                        TransferAttributeType.INITIATION_FLOW.name(),
                        TransferAttributeValue.EXTERNAL_API.name())
                )
            )
        );

        var transferMetadata = new TransferMetadata();
        transferMetadata.setClientId("auto-transfer");
        transferCreationCommand.setTransferMetadata(transferMetadata);

        return publicTransferClient.createTransfer(transferCreationCommand, endToEndId);
    }

    private AutoTransferCreatedEvent buildAutoTransferCreatedEvent(
        IndiaInPersonKycDeferredTopupSetupCommand command, PublicTransferDto transfer) {

        var eventId = UUID.nameUUIDFromBytes(
            ("auto-transfer-created-india-in-person-kyc-" + command.getEndToEndId()).getBytes(StandardCharsets.UTF_8)).toString();

        return AutoTransferCreatedEvent.builder()
            .eventId(eventId)
            .profileId(command.getProfileId())
            .source(
                AutoTransferCreatedEvent.Source.builder()
                    .sourceType(AutoTransferCreatedEvent.SourceType.API_REQUEST)
                    .sourceMetadata(Map.of("endToEndId", command.getEndToEndId().toString()))
                    .build()
            )
            .createdTransfer(
                AutoTransferCreatedEvent.CreatedTransfer.builder()
                    .id(transfer.getId())
                    .quoteUuid(transfer.getQuoteUuid())
                    .sourceCurrency(transfer.getSourceCurrency())
                    .targetCurrency(transfer.getTargetCurrency())
                    .targetRecipientId(transfer.getTargetAccount())
                    .build()
            )
            .build();
    }

    private ProcessResult done() {
        return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
